package main

import (
	"crypto/ed25519"
	"encoding/base64"
	"encoding/binary"
	"encoding/hex"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"time"
)

// License — проверенный ключ активации «Мухосранск клиент».
type License struct {
	Key     string
	ID      string
	Expires time.Time
	Forever bool   // бесплатный ключ free или бессрочный ключ сайта — действует навсегда
	Online  bool   // ключ сайта (MUKH-XXXX-XXXX-XXXX-XXXX), проверяется через Apps Script
	HWID    string // привязка онлайн-ключа к устройству
	Role    string // класс ключа: player / developer / cheat / tester
}

// freeKey — бесплатный ключ: активирует лицензию навсегда, отвязать/удалить его нельзя.
const freeKey = "free"

var foreverTime = time.Date(9999, 12, 31, 23, 59, 59, 0, time.UTC)

func freeLicense() *License {
	return &License{Key: freeKey, ID: freeKey, Expires: foreverTime, Forever: true}
}

func licensePath() string {
	return filepath.Join(appDataDir(), "license.dat")
}

// parseLicenseKey проверяет подпись Ed25519 и срок действия ключа вида MUKH-XXXXX-XXXXX-...
func parseLicenseKey(key string) (*License, error) {
	norm := strings.ToLower(strings.NewReplacer("\r", "", "\n", "", " ", "", "\t", "").Replace(strings.TrimSpace(key)))
	if norm == freeKey {
		return freeLicense(), nil
	}
	s := strings.TrimSpace(key)
	s = strings.ReplaceAll(s, "\r", "")
	s = strings.ReplaceAll(s, "\n", "")
	s = strings.ReplaceAll(s, " ", "")
	if len(s) >= 4 && strings.EqualFold(s[:4], "MUKH") {
		s = s[4:]
	}
	s = strings.NewReplacer("-", "", "_", "").Replace(s)
	blob, err := base64.RawStdEncoding.DecodeString(strings.TrimRight(s, "="))
	if err != nil {
		return nil, errors.New("ключ повреждён (неверный формат)")
	}
	if len(blob) != 13+ed25519.SignatureSize {
		return nil, errors.New("неверная длина ключа")
	}
	payload, sig := blob[:13], blob[13:]
	if payload[0] != 1 {
		return nil, fmt.Errorf("неизвестная версия ключа: %d", payload[0])
	}
	pub, err := base64.StdEncoding.DecodeString(strings.TrimSpace(licensePublicKey))
	if err != nil || len(pub) != ed25519.PublicKeySize {
		return nil, errors.New("в лаунчер встроен некорректный публичный ключ")
	}
	if !ed25519.Verify(ed25519.PublicKey(pub), payload, sig) {
		return nil, errors.New("ключ недействителен (подпись не совпадает)")
	}
	exp := time.Unix(int64(binary.BigEndian.Uint64(payload[1:9])), 0)
	id := hex.EncodeToString(payload[9:13])
	if time.Now().After(exp) {
		return nil, fmt.Errorf("срок действия ключа истёк %s", exp.Format("02.01.2006"))
	}
	return &License{Key: strings.TrimSpace(key), ID: id, Expires: exp}, nil
}

func loadStoredLicense() (*License, error) {
	data, err := os.ReadFile(licensePath())
	if err != nil {
		return nil, errors.New("лицензия не активирована")
	}
	s := strings.TrimSpace(string(data))
	if strings.HasPrefix(s, "{") {
		return loadStoredOnlineLicense(s)
	}
	if isOnlineKeyFormat(s) {
		return activateOnlineKey(s)
	}
	return parseLicenseKey(s)
}

func saveLicense(lic *License) error {
	if err := os.MkdirAll(appDataDir(), 0o755); err != nil {
		return err
	}
	if lic.Online {
		return saveOnlineLicense(lic)
	}
	return os.WriteFile(licensePath(), []byte(lic.Key), 0o600)
}

// removeLicense отвязывает ключ: удаляет license.dat (для ввода другого ключа).
// Бесплатный ключ free не отвязывается: он действует навсегда.
func removeLicense() error {
	if data, err := os.ReadFile(licensePath()); err == nil {
		if strings.EqualFold(strings.TrimSpace(string(data)), freeKey) {
			return errors.New("бесплатный ключ «free» действует навсегда и не может быть отвязан")
		}
	}
	err := os.Remove(licensePath())
	if err != nil && !os.IsNotExist(err) {
		return err
	}
	return nil
}

// activateKey проверяет ключ и сохраняет его в %APPDATA%\MukhosranskClient\license.dat.
// Ключи сайта (MUKH-XXXX-XXXX-XXXX-XXXX) проверяются онлайн через Apps Script,
// ключ free и старые подписанные Ed25519-ключи — офлайн.
func activateKey(key string) (*License, error) {
	s := strings.TrimSpace(key)
	if isOnlineKeyFormat(s) {
		return activateOnlineKey(s)
	}
	lic, err := parseLicenseKey(s)
	if err != nil {
		return nil, err
	}
	if err := saveLicense(lic); err != nil {
		return nil, err
	}
	return lic, nil
}
