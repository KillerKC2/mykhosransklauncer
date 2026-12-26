package main

import (
	"bufio"
	"encoding/binary"
	"errors"
	"fmt"
	"io"
	"net"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"sync"
	"time"
)

// «Обход IP»: трафик игры идёт через SOCKS5-прокси из списка; при каждом включении
// (после выключения) выбирается следующий прокси — IP меняется. Для поддержки логина/пароля
// лаунчер поднимает локальный SOCKS5-релей на 127.0.0.1 и отдаёт игре его адрес
// (-DsocksProxyHost=127.0.0.1 -DsocksProxyPort=...), а сам ходит к выбранному прокси.

type proxyEntry struct {
	Host string
	Port int
	User string
	Pass string
}

func (p proxyEntry) Addr() string {
	return net.JoinHostPort(p.Host, strconv.Itoa(p.Port))
}

func (p proxyEntry) String() string {
	if p.User != "" {
		return fmt.Sprintf("%s@%s", p.User, p.Addr())
	}
	return p.Addr()
}

// parseProxyLine понимает форматы: host:port, host:port:user:pass, user:pass@host:port, socks5://...
func parseProxyLine(line string) (proxyEntry, bool) {
	s := strings.TrimSpace(line)
	if s == "" || strings.HasPrefix(s, "#") || strings.HasPrefix(s, "//") {
		return proxyEntry{}, false
	}
	s = strings.TrimPrefix(s, "socks5://")
	s = strings.TrimPrefix(s, "socks://")
	var user, pass string
	if i := strings.LastIndex(s, "@"); i >= 0 {
		cred := s[:i]
		s = s[i+1:]
		if j := strings.Index(cred, ":"); j >= 0 {
			user, pass = cred[:j], cred[j+1:]
		} else {
			user = cred
		}
	}
	parts := strings.Split(s, ":")
	if len(parts) >= 4 && user == "" {
		user = parts[2]
		pass = parts[3]
		parts = parts[:2]
	}
	if len(parts) < 2 {
		return proxyEntry{}, false
	}
	port, err := strconv.Atoi(strings.TrimSpace(parts[1]))
	if err != nil || port <= 0 || port > 65535 {
		return proxyEntry{}, false
	}
	host := strings.TrimSpace(parts[0])
	if host == "" {
		return proxyEntry{}, false
	}
	return proxyEntry{Host: host, Port: port, User: user, Pass: pass}, true
}

func proxyListPaths(cfg *Config) []string {
	var out []string
	if exe, err := os.Executable(); err == nil {
		out = append(out, filepath.Join(filepath.Dir(exe), "proxies.txt"))
	}
	if cfg != nil && cfg.GameDir != "" {
		out = append(out, filepath.Join(cfg.GameDir, "proxies.txt"))
	}
	return out
}

func loadProxyList(cfg *Config) []proxyEntry {
	var list []proxyEntry
	seen := map[string]bool{}
	add := func(p proxyEntry, ok bool) {
		if !ok {
			return
		}
		k := p.String()
		if !seen[k] {
			seen[k] = true
			list = append(list, p)
		}
	}
	for _, path := range proxyListPaths(cfg) {
		f, err := os.Open(path)
		if err != nil {
			continue
		}
		sc := bufio.NewScanner(f)
		for sc.Scan() {
			add(parseProxyLine(sc.Text()))
		}
		f.Close()
	}
	if cfg != nil {
		for _, s := range cfg.ProxyList {
			add(parseProxyLine(s))
		}
	}
	return list
}

type ipBypassState struct {
	mu    sync.Mutex
	proxy *proxyEntry
	ln    net.Listener
	port  int
}

var ipBypassMgr = &ipBypassState{}

func (m *ipBypassState) Current() (*proxyEntry, int) {
	m.mu.Lock()
	defer m.mu.Unlock()
	if m.proxy == nil {
		return nil, 0
	}
	cp := *m.proxy
	return &cp, m.port
}

func (m *ipBypassState) ensureRelayLocked() error {
	if m.ln != nil {
		return nil
	}
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return err
	}
	m.ln = ln
	if ta, ok := ln.Addr().(*net.TCPAddr); ok {
		m.port = ta.Port
	}
	go m.relayLoop(ln)
	return nil
}

// Enable включает «Обход IP» и выбирает СЛЕДУЮЩИЙ прокси (ротация при каждом включении).
func (m *ipBypassState) Enable(cfg *Config) (string, error) {
	list := loadProxyList(cfg)
	if len(list) == 0 {
		return "", errors.New("список прокси пуст — создай proxies.txt рядом с лаунчером или в папке игры (строки host:port или user:pass@host:port)")
	}
	next := cfg.ProxyIndex + 1
	if next < 0 {
		next = 0
	}
	next %= len(list)
	cfg.ProxyIndex = next
	cfg.IPBypass = true
	m.mu.Lock()
	err := m.ensureRelayLocked()
	if err == nil {
		p := list[next]
		m.proxy = &p
	}
	m.mu.Unlock()
	if err != nil {
		cfg.IPBypass = false
		return "", fmt.Errorf("не удалось запустить локальный прокси-релей: %w", err)
	}
	return fmt.Sprintf("%s (прокси %d из %d)", list[next].String(), next+1, len(list)), nil
}

func (m *ipBypassState) Disable(cfg *Config) {
	cfg.IPBypass = false
	m.mu.Lock()
	m.proxy = nil
	m.mu.Unlock()
}

// Restore восстанавливает обход IP из конфига при запуске лаунчера (без смены прокси).
func (m *ipBypassState) Restore(cfg *Config) (string, error) {
	list := loadProxyList(cfg)
	if len(list) == 0 {
		cfg.IPBypass = false
		return "", errors.New("список прокси пуст — создай proxies.txt рядом с лаунчером или в папке игры")
	}
	idx := cfg.ProxyIndex
	if idx < 0 || idx >= len(list) {
		idx = 0
		cfg.ProxyIndex = idx
	}
	m.mu.Lock()
	err := m.ensureRelayLocked()
	if err == nil {
		p := list[idx]
		m.proxy = &p
	}
	m.mu.Unlock()
	if err != nil {
		cfg.IPBypass = false
		return "", fmt.Errorf("не удалось запустить локальный прокси-релей: %w", err)
	}
	return fmt.Sprintf("%s (прокси %d из %d)", list[idx].String(), idx+1, len(list)), nil
}

// ---------------- SOCKS5-релей (клиент -> лаунчер -> SOCKS5-прокси -> цель) ----------------

func (m *ipBypassState) relayLoop(ln net.Listener) {
	for {
		c, err := ln.Accept()
		if err != nil {
			return
		}
		go m.handleClient(c)
	}
}

func (m *ipBypassState) handleClient(client net.Conn) {
	defer client.Close()
	_ = client.SetDeadline(time.Now().Add(30 * time.Second))
	br := bufio.NewReader(client)
	hdr := make([]byte, 2)
	if _, err := io.ReadFull(br, hdr); err != nil || hdr[0] != 5 {
		return
	}
	methods := make([]byte, int(hdr[1]))
	if _, err := io.ReadFull(br, methods); err != nil {
		return
	}
	if _, err := client.Write([]byte{5, 0}); err != nil {
		return
	}
	req, err := readSocksRequest(br)
	if err != nil {
		return
	}
	pr, _ := m.Current()
	if pr == nil {
		_, _ = client.Write([]byte{5, 1, 0, 1, 0, 0, 0, 0, 0, 0})
		return
	}
	up, err := dialSocks5(*pr, req.addrPort())
	if err != nil {
		_, _ = client.Write([]byte{5, 5, 0, 1, 0, 0, 0, 0, 0, 0})
		return
	}
	defer up.Close()
	_ = client.SetDeadline(time.Time{})
	if _, err := client.Write([]byte{5, 0, 0, 1, 0, 0, 0, 0, 0, 0}); err != nil {
		return
	}
	done := make(chan struct{}, 2)
	go func() {
		_, _ = io.Copy(up, br)
		done <- struct{}{}
	}()
	go func() {
		_, _ = io.Copy(client, up)
		done <- struct{}{}
	}()
	<-done
}

type socksRequest struct {
	host string
	port int
}

func (r socksRequest) addrPort() string {
	return net.JoinHostPort(r.host, strconv.Itoa(r.port))
}

func readSocksRequest(r io.Reader) (socksRequest, error) {
	hdr := make([]byte, 4)
	if _, err := io.ReadFull(r, hdr); err != nil {
		return socksRequest{}, err
	}
	if hdr[0] != 5 || hdr[1] != 1 {
		return socksRequest{}, errors.New("поддерживается только CONNECT")
	}
	var host string
	switch hdr[3] {
	case 1:
		b := make([]byte, 4)
		if _, err := io.ReadFull(r, b); err != nil {
			return socksRequest{}, err
		}
		host = net.IP(b).String()
	case 4:
		b := make([]byte, 16)
		if _, err := io.ReadFull(r, b); err != nil {
			return socksRequest{}, err
		}
		host = net.IP(b).String()
	case 3:
		lb := make([]byte, 1)
		if _, err := io.ReadFull(r, lb); err != nil {
			return socksRequest{}, err
		}
		b := make([]byte, int(lb[0]))
		if _, err := io.ReadFull(r, b); err != nil {
			return socksRequest{}, err
		}
		host = string(b)
	default:
		return socksRequest{}, errors.New("неизвестный тип адреса")
	}
	pb := make([]byte, 2)
	if _, err := io.ReadFull(r, pb); err != nil {
		return socksRequest{}, err
	}
	return socksRequest{host: host, port: int(binary.BigEndian.Uint16(pb))}, nil
}

// dialSocks5 подключается к SOCKS5-прокси (с опциональной авторизацией user/pass)
// и открывает туннель к цели target ("host:port").
func dialSocks5(p proxyEntry, target string) (net.Conn, error) {
	conn, err := net.DialTimeout("tcp", p.Addr(), 15*time.Second)
	if err != nil {
		return nil, err
	}
	fail := func(e error) (net.Conn, error) {
		conn.Close()
		return nil, e
	}
	if p.User != "" {
		if _, err := conn.Write([]byte{5, 2, 0, 2}); err != nil {
			return fail(err)
		}
	} else {
		if _, err := conn.Write([]byte{5, 1, 0}); err != nil {
			return fail(err)
		}
	}
	resp := make([]byte, 2)
	if _, err := io.ReadFull(conn, resp); err != nil {
		return fail(err)
	}
	if resp[0] != 5 {
		return fail(errors.New("это не SOCKS5-прокси"))
	}
	switch resp[1] {
	case 0:
	case 2:
		if p.User == "" {
			return fail(errors.New("прокси требует логин/пароль"))
		}
		if len(p.User) > 255 || len(p.Pass) > 255 {
			return fail(errors.New("слишком длинный логин/пароль прокси"))
		}
		buf := []byte{1, byte(len(p.User))}
		buf = append(buf, p.User...)
		buf = append(buf, byte(len(p.Pass)))
		buf = append(buf, p.Pass...)
		if _, err := conn.Write(buf); err != nil {
			return fail(err)
		}
		ar := make([]byte, 2)
		if _, err := io.ReadFull(conn, ar); err != nil {
			return fail(err)
		}
		if ar[1] != 0 {
			return fail(errors.New("прокси отклонил логин/пароль"))
		}
	default:
		return fail(errors.New("прокси не принял способ авторизации"))
	}
	host, portStr, err := net.SplitHostPort(target)
	if err != nil {
		return fail(err)
	}
	port, err := strconv.Atoi(portStr)
	if err != nil || port <= 0 || port > 65535 {
		return fail(errors.New("неверный порт цели"))
	}
	if len(host) > 255 {
		return fail(errors.New("слишком длинный адрес цели"))
	}
	req := []byte{5, 1, 0, 3, byte(len(host))}
	req = append(req, host...)
	req = append(req, byte(port>>8), byte(port&0xff))
	if _, err := conn.Write(req); err != nil {
		return fail(err)
	}
	rr := make([]byte, 4)
	if _, err := io.ReadFull(conn, rr); err != nil {
		return fail(err)
	}
	if rr[0] != 5 || rr[1] != 0 {
		code := byte(0)
		if len(rr) > 1 {
			code = rr[1]
		}
		return fail(fmt.Errorf("прокси отклонил подключение к %s (код %d)", target, code))
	}
	switch rr[3] {
	case 1:
		if _, err := io.ReadFull(conn, make([]byte, 4+2)); err != nil {
			return fail(err)
		}
	case 4:
		if _, err := io.ReadFull(conn, make([]byte, 16+2)); err != nil {
			return fail(err)
		}
	case 3:
		lb := make([]byte, 1)
		if _, err := io.ReadFull(conn, lb); err != nil {
			return fail(err)
		}
		if _, err := io.ReadFull(conn, make([]byte, int(lb[0])+2)); err != nil {
			return fail(err)
		}
	default:
		return fail(errors.New("неизвестный ответ прокси"))
	}
	return conn, nil
}
