package main

import (
	"encoding/json"
	"os"
	"path/filepath"
	"runtime"
	"strings"
)

// Config лаунчера. Хранится в %APPDATA%\RealLyVisuals\launcher.json.
type Config struct {
	Nickname    string   `json:"nickname"`
	GameDir     string   `json:"gameDir"`
	RAMMB       int      `json:"ramMb"`
	Repo        string   `json:"repo"`        // owner/repo на GitHub, откуда берётся релиз клиента
	ManifestURL string   `json:"manifestUrl"` // если задан — используется вместо URL релиза GitHub
	JavaPath    string   `json:"javaPath"`    // необязательно: путь к javaw.exe
	MCVersion   string   `json:"mcVersion"`   // по умолчанию 1.21.11
	IPBypass    bool     `json:"ipBypass"`    // «Обход IP»: трафик игры через SOCKS5-прокси
	ProxyIndex  int      `json:"proxyIndex"`  // индекс последнего использованного прокси (ротация при вкл/выкл)
	ProxyList   []string `json:"proxyList"`   // резервный список прокси, если нет proxies.txt
}

const (
	defaultMCVersion    = "1.21.11"
	defaultFabricLoader = ""                             // выбирается автоматически (последний стабильный с meta.fabricmc.net)
	defaultRepo         = "KillerKC2/mykhosransklauncer" // встроенный GitHub-репозиторий обновлений
	defaultRAM          = 2048
	minRAM              = 1024
	maxRAM              = 8192
)

const (
	appDataName    = "MukhosranskClient"
	legacyDataName = "RealLyVisuals"
)

func baseAppDataDir() string {
	dir, err := os.UserConfigDir() // %APPDATA%
	if err != nil || dir == "" {
		home, _ := os.UserHomeDir()
		dir = filepath.Join(home, "AppData", "Roaming")
	}
	return dir
}

// appDataDir — папка данных лаунчера. При первом запуске переносит данные
// старого имени (%APPDATA%\RealLyVisuals), чтобы сохранить настройки, лицензию,
// миры и моды.
func appDataDir() string {
	base := baseAppDataDir()
	newDir := filepath.Join(base, appDataName)
	oldDir := filepath.Join(base, legacyDataName)
	if _, err := os.Stat(newDir); os.IsNotExist(err) {
		if _, err := os.Stat(oldDir); err == nil {
			if err := os.Rename(oldDir, newDir); err != nil {
				return oldDir
			}
		}
	}
	return newDir
}

func configPath() string {
	return filepath.Join(appDataDir(), "launcher.json")
}

func defaultConfig() *Config {
	return &Config{
		Nickname:   "Player",
		GameDir:    filepath.Join(appDataDir(), "game"),
		RAMMB:      defaultRAM,
		Repo:       defaultRepo,
		MCVersion:  defaultMCVersion,
		ProxyIndex: -1,
	}
}

func loadConfig() *Config {
	cfg := defaultConfig()
	data, err := os.ReadFile(configPath())
	if err == nil {
		_ = json.Unmarshal(data, cfg)
	}
	if cfg.MCVersion == "" {
		cfg.MCVersion = defaultMCVersion
	}
	if strings.TrimSpace(cfg.Repo) == "" {
		cfg.Repo = defaultRepo
	}
	// путь к игре мог остаться от старого имени папки данных — перенаправляем
	oldBase := filepath.Join(baseAppDataDir(), legacyDataName)
	if cfg.GameDir != "" && strings.HasPrefix(strings.ToLower(cfg.GameDir), strings.ToLower(oldBase)) {
		cfg.GameDir = filepath.Join(appDataDir(), "game")
	}
	if cfg.GameDir == "" {
		cfg.GameDir = filepath.Join(appDataDir(), "game")
	}
	if cfg.RAMMB < minRAM {
		cfg.RAMMB = defaultRAM
	}
	if cfg.RAMMB > maxRAM {
		cfg.RAMMB = maxRAM
	}
	if cfg.Nickname == "" {
		cfg.Nickname = "Player"
	}
	return cfg
}

func (c *Config) save() error {
	if err := os.MkdirAll(appDataDir(), 0o755); err != nil {
		return err
	}
	data, err := json.MarshalIndent(c, "", "  ")
	if err != nil {
		return err
	}
	tmp := configPath() + ".tmp"
	if err := os.WriteFile(tmp, data, 0o644); err != nil {
		return err
	}
	return os.Rename(tmp, configPath())
}

func (c *Config) modsDir() string {
	return filepath.Join(c.GameDir, "mods")
}

func (c *Config) customModulesDir() string {
	return filepath.Join(c.GameDir, "config", "mukhosransk", "modules")
}

func (c *Config) manifestURL() string {
	if c.ManifestURL != "" {
		return c.ManifestURL
	}
	repo := strings.TrimSpace(strings.TrimPrefix(c.Repo, "https://github.com/"))
	repo = strings.TrimSuffix(repo, "/")
	if repo == "" {
		return ""
	}
	return "https://github.com/" + repo + "/releases/latest/download/version.json"
}

// exeDir — папка, где лежит лаунчер (для поиска локально собранного jar).
func exeDir() string {
	exe, err := os.Executable()
	if err != nil {
		return "."
	}
	return filepath.Dir(exe)
}

var _ = runtime.GOOS
