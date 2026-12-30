package main

import (
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"os"
	"strings"
	"sync"
	"syscall"
	"time"
	"unsafe"
)

// licenseAPIURL — веб-приложение Google Apps Script из папки google-sites-keys (Code.gs).
// Ключи, созданные в админ-панели сайта (MUKH-XXXX-XXXX-XXXX-XXXX), проверяются онлайн
// и привязываются к HWID устройства.
const licenseAPIURL = "https://script.google.com/macros/s/AKfycbwhV0PFBHbbhBKjYuGkAF9MrmA62pmlSlZlyQG6E42QAFtRZXybuV_4MTysQmbbayMH/exec"

type onlineLicenseResp struct {
	OK      bool   `json:"ok"`
	Error   string `json:"error"`
	Key     string `json:"key"`
	Expires string `json:"expires"`
	HWID    string `json:"hwid"`
	Role    string `json:"role"`
}

type storedOnlineLicense struct {
	Key     string `json:"key"`
	HWID    string `json:"hwid"`
	Expires string `json:"expires"`
	Role    string `json:"role"`
}

// normalizeRole приводит класс ключа к player / developer / cheat / tester.
func normalizeRole(v string) string {
	s := strings.ToLower(strings.TrimSpace(v))
	switch s {
	case "admin", "админ", "админ-ключ", "admin-key":
		return "admin"
	case "developer", "dev", "разработчик":
		return "developer"
	case "cheat", "чит", "чит-ключ":
		return "cheat"
	case "tester", "test", "тестер":
		return "tester"
	default:
		return "player"
	}
}

func roleDisplayName(role string) string {
	switch normalizeRole(role) {
	case "admin":
		return "Админ"
	case "developer":
		return "Разработчик"
	case "cheat":
		return "Чит-ключ"
	case "tester":
		return "Тестер"
	default:
		return "Игрок"
	}
}

var (
	machineHWIDOnce sync.Once
	machineHWIDVal  string
)

// machineHWID — стабильный идентификатор компьютера для привязки ключа.
// Строится из MachineGuid Windows и одинаков при каждом запуске лаунчера.
func machineHWID() string {
	machineHWIDOnce.Do(func() {
		raw := readMachineGuid()
		if raw == "" {
			raw, _ = os.Hostname()
		}
		sum := sha256.Sum256([]byte("mukhosransk-hwid:" + strings.ToLower(strings.TrimSpace(raw))))
		machineHWIDVal = "PC-" + strings.ToUpper(hex.EncodeToString(sum[:4]))
	})
	return machineHWIDVal
}

func readMachineGuid() string {
	sub, err := syscall.UTF16PtrFromString(`SOFTWARE\Microsoft\Cryptography`)
	if err != nil {
		return ""
	}
	var h syscall.Handle
	if err := syscall.RegOpenKeyEx(syscall.HKEY_LOCAL_MACHINE, sub, 0, syscall.KEY_READ, &h); err != nil {
		return ""
	}
	defer syscall.RegCloseKey(h)
	name, err := syscall.UTF16PtrFromString("MachineGuid")
	if err != nil {
		return ""
	}
	buf := make([]byte, 256)
	n := uint32(len(buf))
	var typ uint32
	if err := syscall.RegQueryValueEx(h, name, nil, &typ, &buf[0], &n); err != nil || n == 0 {
		return ""
	}
	u16 := (*[128]uint16)(unsafe.Pointer(&buf[0]))[: n/2 : n/2]
	return syscall.UTF16ToString(u16)
}

// isOnlineKeyFormat — ключ, выданный сайтом/админ-панелью: MUKH-XXXX-XXXX-XXXX-XXXX
// (старый префикс RLV- тоже принимаем).
func isOnlineKeyFormat(key string) bool {
	s := strings.ToUpper(strings.TrimSpace(key))
	if len(s) != 24 {
		return false
	}
	if !strings.HasPrefix(s, "MUKH-") && !strings.HasPrefix(s, "RLV-") {
		return false
	}
	parts := strings.Split(s[5:], "-")
	if len(parts) != 4 {
		return false
	}
	for _, p := range parts {
		if len(p) != 4 {
			return false
		}
		for _, c := range p {
			if !((c >= '0' && c <= '9') || (c >= 'A' && c <= 'F')) {
				return false
			}
		}
	}
	return true
}

func parseOnlineExpiry(s string) (time.Time, bool, error) {
	raw := strings.TrimSpace(s)
	low := strings.ToLower(raw)
	if low == "" || low == "forever" {
		return foreverTime, true, nil
	}
	layouts := []string{time.RFC3339Nano, time.RFC3339, "2006-01-02T15:04:05.000Z", "2006-01-02 15:04:05", "2006-01-02"}
	for _, layout := range layouts {
		if t, err := time.Parse(layout, raw); err == nil {
			return t, false, nil
		}
	}
	return time.Time{}, false, fmt.Errorf("некорректный срок действия ключа: %q", raw)
}

func onlineErrorText(code string) string {
	switch strings.ToLower(strings.TrimSpace(code)) {
	case "not_found":
		return "ключ не найден"
	case "disabled":
		return "ключ выключен владельцем"
	case "expired":
		return "срок действия ключа истёк"
	case "hwid_mismatch":
		return "ключ привязан к другому устройству"
	case "no_key":
		return "пустой ключ"
	case "forbidden":
		return "доступ запрещён"
	case "network":
		return "нет связи с сервером ключей"
	default:
		if strings.TrimSpace(code) == "" {
			return "сервер отклонил ключ"
		}
		return "сервер отклонил ключ (" + code + ")"
	}
}

func onlineLicenseRequest(action, key, hwid string) (*onlineLicenseResp, error) {
	q := url.Values{}
	q.Set("action", action)
	q.Set("key", key)
	if hwid != "" {
		q.Set("hwid", hwid)
	}
	endpoint := licenseAPIURL + "?" + q.Encode()
	client := &http.Client{Timeout: 6 * time.Second}
	resp, err := client.Get(endpoint)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	body, err := io.ReadAll(io.LimitReader(resp.Body, 64<<10))
	if err != nil {
		return nil, err
	}
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		return nil, fmt.Errorf("HTTP %d", resp.StatusCode)
	}
	txt := strings.TrimSpace(strings.TrimPrefix(string(body), "\ufeff"))
	if txt == "" || strings.HasPrefix(txt, "<") {
		return nil, errors.New("некорректный ответ сервера ключей")
	}
	var out onlineLicenseResp
	if err := json.Unmarshal([]byte(txt), &out); err != nil {
		return nil, err
	}
	return &out, nil
}

func licenseFromOnlineResponse(key, hwid string, r *onlineLicenseResp) (*License, error) {
	if r == nil {
		return nil, errors.New("пустой ответ сервера ключей")
	}
	if !r.OK {
		return nil, errors.New(onlineErrorText(r.Error))
	}
	exp, forever, err := parseOnlineExpiry(r.Expires)
	if err != nil {
		return nil, err
	}
	if !forever && time.Now().After(exp) {
		return nil, fmt.Errorf("срок действия ключа истёк %s", exp.Format("02.01.2006"))
	}
	bound := strings.TrimSpace(r.HWID)
	if bound == "" {
		bound = hwid
	}
	return &License{Key: key, ID: key, Expires: exp, Forever: forever, Online: true, HWID: bound, Role: normalizeRole(r.Role)}, nil
}

func activateOnlineKey(key string) (*License, error) {
	key = strings.ToUpper(strings.TrimSpace(key))
	hwid := machineHWID()
	resp, err := onlineLicenseRequest("activate", key, hwid)
	if err != nil {
		return nil, fmt.Errorf("нет связи с сервером ключей: %v", err)
	}
	lic, err := licenseFromOnlineResponse(key, hwid, resp)
	if err != nil {
		return nil, err
	}
	if err := saveLicense(lic); err != nil {
		return nil, err
	}
	return lic, nil
}

func saveOnlineLicense(lic *License) error {
	exp := "forever"
	if !lic.Forever {
		exp = lic.Expires.UTC().Format(time.RFC3339)
	}
	data, err := json.Marshal(storedOnlineLicense{Key: lic.Key, HWID: lic.HWID, Expires: exp, Role: normalizeRole(lic.Role)})
	if err != nil {
		return err
	}
	return os.WriteFile(licensePath(), data, 0o600)
}

func loadStoredOnlineLicense(data string) (*License, error) {
	var st storedOnlineLicense
	if err := json.Unmarshal([]byte(data), &st); err != nil {
		return nil, errors.New("лицензия повреждена")
	}
	key := strings.ToUpper(strings.TrimSpace(st.Key))
	if key == "" {
		return nil, errors.New("лицензия повреждена")
	}
	exp, forever, err := parseOnlineExpiry(st.Expires)
	if err != nil {
		return nil, err
	}
	if !forever && time.Now().After(exp) {
		return nil, fmt.Errorf("срок действия ключа истёк %s", exp.Format("02.01.2006"))
	}
	cur := machineHWID()
	stored := strings.TrimSpace(st.HWID)
	if stored != "" && !strings.EqualFold(stored, cur) {
		return nil, errors.New("ключ привязан к другому устройству")
	}
	lic := &License{Key: key, ID: key, Expires: exp, Forever: forever, Online: true, HWID: cur, Role: normalizeRole(st.Role)}
	// Проверяем ключ на сервере: если его выключили или срок истёк — доступ закрываем.
	// Если интернета нет — разрешаем по сохранённому сроку до его окончания.
	resp, err := onlineLicenseRequest("validate", key, cur)
	if err == nil {
		fresh, ferr := licenseFromOnlineResponse(key, cur, resp)
		if ferr != nil {
			return nil, ferr
		}
		lic = fresh
		_ = saveLicense(lic)
	}
	return lic, nil
}

// storedLicenseRole читает класс сохранённого ключа без запроса к серверу.
func storedLicenseRole() string {
	data, err := os.ReadFile(licensePath())
	if err != nil {
		return "player"
	}
	s := strings.TrimSpace(string(data))
	if strings.HasPrefix(s, "{") {
		var st storedOnlineLicense
		if json.Unmarshal([]byte(s), &st) == nil {
			return normalizeRole(st.Role)
		}
	}
	return "player"
}
