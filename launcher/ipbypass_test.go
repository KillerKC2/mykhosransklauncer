package main

import (
	"encoding/binary"
	"io"
	"net"
	"strconv"
	"testing"
)

func TestParseProxyLine(t *testing.T) {
	cases := []struct {
		line string
		ok   bool
		user string
		host string
		port int
		pass string
	}{
		{"1.2.3.4:1080", true, "", "1.2.3.4", 1080, ""},
		{"socks5://proxy.example.com:9050", true, "", "proxy.example.com", 9050, ""},
		{"user:pass@5.6.7.8:1080", true, "user", "5.6.7.8", 1080, "pass"},
		{"5.6.7.8:1080:user:pass", true, "user", "5.6.7.8", 1080, "pass"},
		{"# comment", false, "", "", 0, ""},
		{"badline", false, "", "", 0, ""},
		{"host:99999", false, "", "", 0, ""},
	}
	for _, c := range cases {
		p, ok := parseProxyLine(c.line)
		if ok != c.ok {
			t.Fatalf("parseProxyLine(%q) ok=%v want %v", c.line, ok, c.ok)
		}
		if !ok {
			continue
		}
		if p.Host != c.host || p.Port != c.port || p.User != c.user || p.Pass != c.pass {
			t.Fatalf("parseProxyLine(%q) = %+v", c.line, p)
		}
	}
}

// Мини-сервер SOCKS5 без авторизации, который после CONNECT просто эхом возвращает данные.
func startEchoSocks(t *testing.T) (int, func()) {
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	go func() {
		for {
			c, err := ln.Accept()
			if err != nil {
				return
			}
			go func(c net.Conn) {
				defer c.Close()
				hdr := make([]byte, 2)
				if _, err := io.ReadFull(c, hdr); err != nil {
					return
				}
				methods := make([]byte, int(hdr[1]))
				if _, err := io.ReadFull(c, methods); err != nil {
					return
				}
				c.Write([]byte{5, 0})
				req, err := readSocksRequest(c)
				_ = req
				if err != nil {
					return
				}
				c.Write([]byte{5, 0, 0, 1, 0, 0, 0, 0, 0, 0})
				io.Copy(c, c)
			}(c)
		}
	}()
	port := ln.Addr().(*net.TCPAddr).Port
	return port, func() { ln.Close() }
}

func TestDialSocks5AndRelay(t *testing.T) {
	upPort, stopUp := startEchoSocks(t)
	defer stopUp()

	// 1) напрямую через SOCKS5-клиент
	conn, err := dialSocks5(proxyEntry{Host: "127.0.0.1", Port: upPort}, "example.com:80")
	if err != nil {
		t.Fatalf("dialSocks5: %v", err)
	}
	conn.Write([]byte("ping"))
	buf := make([]byte, 4)
	if _, err := io.ReadFull(conn, buf); err != nil || string(buf) != "ping" {
		t.Fatalf("echo via socks5: %q err=%v", buf, err)
	}
	conn.Close()

	// 2) через локальный релей лаунчера (цепочка клиент -> релей -> прокси)
	cfg := &Config{ProxyIndex: -1, ProxyList: []string{"127.0.0.1:" + strconv.Itoa(upPort)}}
	msg, err := ipBypassMgr.Enable(cfg)
	if err != nil {
		t.Fatalf("Enable: %v", err)
	}
	if msg == "" {
		t.Fatal("empty msg")
	}
	_, relayPort := ipBypassMgr.Current()
	if relayPort <= 0 {
		t.Fatal("relay port not set")
	}
	rc, err := net.Dial("tcp", net.JoinHostPort("127.0.0.1", strconv.Itoa(relayPort)))
	if err != nil {
		t.Fatalf("dial relay: %v", err)
	}
	rc.Write([]byte{5, 1, 0})
	r2 := make([]byte, 2)
	if _, err := io.ReadFull(rc, r2); err != nil || r2[1] != 0 {
		t.Fatalf("relay greeting: %v %v", r2, err)
	}
	host := "example.com"
	req := []byte{5, 1, 0, 3, byte(len(host))}
	req = append(req, host...)
	req = append(req, 0, 80)
	rc.Write(req)
	rr := make([]byte, 10)
	if _, err := io.ReadFull(rc, rr); err != nil || rr[1] != 0 {
		t.Fatalf("relay connect: %v %v", rr, err)
	}
	rc.Write([]byte("pong"))
	rb := make([]byte, 4)
	if _, err := io.ReadFull(rc, rb); err != nil || string(rb) != "pong" {
		t.Fatalf("echo via relay: %q err=%v", rb, err)
	}
	rc.Close()

	// 3) ротация: выкл -> вкл выбирает следующий прокси
	cfg.ProxyList = []string{"127.0.0.1:" + strconv.Itoa(upPort), "127.0.0.1:" + strconv.Itoa(upPort+1)}
	cfg.ProxyIndex = 0
	ipBypassMgr.Disable(cfg)
	_, err = ipBypassMgr.Enable(cfg)
	if err != nil {
		t.Fatalf("Enable 2: %v", err)
	}
	if cfg.ProxyIndex != 1 {
		t.Fatalf("rotation: index=%d want 1", cfg.ProxyIndex)
	}
	pr, _ := ipBypassMgr.Current()
	if pr == nil || pr.Port != upPort+1 {
		t.Fatalf("rotation proxy: %+v", pr)
	}
	ipBypassMgr.Disable(cfg)
	// 4) проверка заголовка SOCKS5-ответа (IPv4): просто заглушка, чтобы binary использовался
	_ = binary.BigEndian
}
