package main

import (
	"bytes"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"image/png"
	"io"
	"net/http"
	"net/url"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"time"
)

// launcherSkinAppPath — выбранный в лаунчере скин (PNG 64×64 или 64×32).
func launcherSkinAppPath() string {
	return filepath.Join(appDataDir(), "skin.png")
}

func launcherSkinExists() bool {
	st, err := os.Stat(launcherSkinAppPath())
	return err == nil && !st.IsDir() && st.Size() > 24
}

func validateSkinBytes(data []byte) error {
	if len(data) < 24 || len(data) > 2<<20 {
		return errors.New("файл скина пуст или больше 2 МБ")
	}
	cfg, err := png.DecodeConfig(bytes.NewReader(data))
	if err != nil {
		return errors.New("это не PNG-файл")
	}
	if cfg.Width != 64 || (cfg.Height != 64 && cfg.Height != 32) {
		return fmt.Errorf("нужен скин 64×64 или 64×32 (выбран %d×%d)", cfg.Width, cfg.Height)
	}
	return nil
}

func storedLicenseKey() string {
	data, err := os.ReadFile(licensePath())
	if err != nil {
		return ""
	}
	s := strings.TrimSpace(string(data))
	if strings.HasPrefix(s, "{") {
		var st storedOnlineLicense
		if json.Unmarshal([]byte(s), &st) == nil {
			k := strings.ToUpper(strings.TrimSpace(st.Key))
			if k != "" && !strings.EqualFold(k, freeKey) {
				return k
			}
		}
	}
	return ""
}

// writeGameSkin копирует скин в папку игры для мода (config/mukhosransk).
func writeGameSkin(gameDir string, data []byte) error {
	dir := filepath.Join(gameDir, "config", "mukhosransk", "skins")
	if err := os.MkdirAll(dir, 0o755); err != nil {
		return err
	}
	if err := os.WriteFile(filepath.Join(dir, "launcher.png"), data, 0o644); err != nil {
		return err
	}
	return os.WriteFile(filepath.Join(gameDir, "config", "mukhosransk", "skin.txt"), []byte("launcher.png"), 0o644)
}

func removeGameSkinSelection(gameDir string) {
	_ = os.Remove(filepath.Join(gameDir, "config", "mukhosransk", "skins", "launcher.png"))
	_ = os.Remove(filepath.Join(gameDir, "config", "mukhosransk", "skin.txt"))
}

func cleanNick(nick string) string {
	var b strings.Builder
	for _, r := range strings.TrimSpace(nick) {
		if (r >= 'A' && r <= 'Z') || (r >= 'a' && r <= 'z') || (r >= '0' && r <= '9') || r == '_' {
			b.WriteRune(r)
			if b.Len() >= 16 {
				break
			}
		}
	}
	return b.String()
}

// postFormFollow отправляет POST и повторяет его при редиректах Apps Script (302 на googleusercontent).
func postFormFollow(endpoint string, form url.Values) ([]byte, error) {
	body := []byte(form.Encode())
	client := &http.Client{Timeout: 15 * time.Second, CheckRedirect: func(req *http.Request, via []*http.Request) error {
		return http.ErrUseLastResponse
	}}
	target := endpoint
	for i := 0; i < 5; i++ {
		req, err := http.NewRequest(http.MethodPost, target, bytes.NewReader(body))
		if err != nil {
			return nil, err
		}
		req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
		req.Header.Set("User-Agent", "MukhosranskLauncher/2.3.5")
		resp, err := client.Do(req)
		if err != nil {
			return nil, err
		}
		loc := resp.Header.Get("Location")
		if resp.StatusCode >= 300 && resp.StatusCode < 400 && loc != "" {
			_ = resp.Body.Close()
			target = loc
			continue
		}
		defer resp.Body.Close()
		data, _ := io.ReadAll(io.LimitReader(resp.Body, 128<<10))
		if resp.StatusCode < 200 || resp.StatusCode >= 300 {
			return nil, fmt.Errorf("HTTP %d", resp.StatusCode)
		}
		return data, nil
	}
	return nil, errors.New("слишком много редиректов")
}

func uploadLauncherSkin(key, nick string, data []byte) error {
	n := cleanNick(nick)
	if n == "" {
		return errors.New("сначала укажи никнейм")
	}
	if key == "" {
		return nil // бесплатный/локальный ключ — скин остаётся только локальным
	}
	form := url.Values{}
	form.Set("action", "skin_set")
	form.Set("key", key)
	form.Set("nick", n)
	form.Set("png", base64.StdEncoding.EncodeToString(data))
	body, err := postFormFollow(licenseAPIURL, form)
	if err != nil {
		return fmt.Errorf("нет связи с сервером скинов: %v", err)
	}
	var out struct {
		OK    bool   `json:"ok"`
		Error string `json:"error"`
	}
	if err := json.Unmarshal(body, &out); err != nil {
		return errors.New("некорректный ответ сервера скинов")
	}
	if !out.OK {
		if out.Error == "forbidden" {
			return errors.New("ключ не подходит для загрузки скина")
		}
		return fmt.Errorf("сервер отклонил скин (%s)", out.Error)
	}
	return nil
}

func deleteRemoteSkin(key, nick string) error {
	n := cleanNick(nick)
	if key == "" || n == "" {
		return nil
	}
	form := url.Values{}
	form.Set("action", "skin_delete")
	form.Set("key", key)
	form.Set("nick", n)
	_, err := postFormFollow(licenseAPIURL, form)
	return err
}

func pickSkinFile() (string, error) {
	ps := `Add-Type -AssemblyName System.Windows.Forms; ` +
		`$d = New-Object System.Windows.Forms.OpenFileDialog; ` +
		`$d.Title = 'Выбери скин Minecraft (PNG 64x64 или 64x32)'; ` +
		`$d.Filter = 'PNG-скин (*.png)|*.png'; ` +
		`if ($d.ShowDialog() -eq [System.Windows.Forms.DialogResult]::OK) { [Console]::Out.Write($d.FileName) }`
	cmd := exec.Command("powershell.exe", "-NoProfile", "-STA", "-Command", ps)
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	out, err := cmd.Output()
	if err != nil {
		return "", errors.New("не удалось открыть выбор файла")
	}
	p := strings.TrimSpace(string(out))
	if p == "" {
		return "", nil
	}
	return p, nil
}

func (u *UI) setSkinStatus(msg string, isErr bool) {
	u.skinMu.Lock()
	u.skinMsg = msg
	u.skinMsgErr = isErr
	u.skinMu.Unlock()
	if u.hwnd != 0 {
		pInvalidateRect.Call(u.hwnd, 0, 0)
	}
}

func (u *UI) currentNick() string {
	nick := strings.TrimSpace(string(u.nick))
	if nick == "" {
		nick = u.cfg.Nickname
	}
	return nick
}

func (u *UI) pickAndApplySkin() {
	u.skinMu.Lock()
	if u.skinBusy {
		u.skinMu.Unlock()
		return
	}
	u.skinBusy = true
	u.skinMu.Unlock()
	go func() {
		defer func() {
			u.skinMu.Lock()
			u.skinBusy = false
			u.skinMu.Unlock()
			if u.hwnd != 0 {
				pInvalidateRect.Call(u.hwnd, 0, 0)
			}
		}()
		u.setSkinStatus("Открываю выбор файла...", false)
		path, err := pickSkinFile()
		if err != nil {
			u.setSkinStatus(err.Error(), true)
			return
		}
		if path == "" {
			u.setSkinStatus("Выбор скина отменён", false)
			return
		}
		data, err := os.ReadFile(path)
		if err != nil {
			u.setSkinStatus("Не удалось прочитать файл", true)
			return
		}
		if err := validateSkinBytes(data); err != nil {
			u.setSkinStatus(err.Error(), true)
			return
		}
		if err := os.MkdirAll(appDataDir(), 0o755); err != nil {
			u.setSkinStatus("Ошибка записи в папку лаунчера", true)
			return
		}
		if err := os.WriteFile(launcherSkinAppPath(), data, 0o644); err != nil {
			u.setSkinStatus("Ошибка сохранения скина", true)
			return
		}
		if err := writeGameSkin(u.cfg.GameDir, data); err != nil {
			u.setSkinStatus("Скин сохранён, но не записался в папку игры", true)
			return
		}
		nick := u.currentNick()
		if key := storedLicenseKey(); key != "" {
			if err := uploadLauncherSkin(key, nick, data); err != nil {
				u.setSkinStatus("Скин сохранён локально; общий: "+err.Error(), true)
				return
			}
			u.setSkinStatus("Скин сохранён и загружен для ника "+cleanNick(nick), false)
		} else {
			u.setSkinStatus("Скин сохранён локально (ключ не подключён к серверу)", false)
		}
	}()
}

func (u *UI) clearLauncherSkin() {
	_ = os.Remove(launcherSkinAppPath())
	removeGameSkinSelection(u.cfg.GameDir)
	nick := u.currentNick()
	key := storedLicenseKey()
	go func() {
		if key != "" {
			_ = deleteRemoteSkin(key, nick)
		}
	}()
	u.setSkinStatus("Скин сброшен — ванильный вид", false)
}

// syncSkinOnPlay перезаписывает скин в папке игры и обновляет его на сервере под текущим ником.
func (u *UI) syncSkinOnPlay(nick string) {
	path := launcherSkinAppPath()
	data, err := os.ReadFile(path)
	if err != nil {
		return
	}
	if err := validateSkinBytes(data); err != nil {
		return
	}
	_ = writeGameSkin(u.cfg.GameDir, data)
	if key := storedLicenseKey(); key != "" {
		if err := uploadLauncherSkin(key, nick, data); err != nil {
			if u.eng != nil {
				u.eng.logf("Скин: не загружен на сервер — %v", err)
			}
		} else if u.eng != nil {
			u.eng.logf("Скин: загружен для ника %s", cleanNick(nick))
		}
	}
}
