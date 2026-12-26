package main

import (
	"encoding/json"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strconv"
	"strings"
	"time"
)

type ghAsset struct {
	Name   string `json:"name"`
	URL    string `json:"browser_download_url"`
	Size   int64  `json:"size"`
	Digest string `json:"digest"`
}

type ghRelease struct {
	TagName string    `json:"tag_name"`
	Name    string    `json:"name"`
	Body    string    `json:"body"`
	Assets  []ghAsset `json:"assets"`
}

func normalizeRepo(repo string) string {
	repo = strings.TrimSpace(repo)
	repo = strings.TrimPrefix(repo, "https://github.com/")
	repo = strings.TrimPrefix(repo, "http://github.com/")
	repo = strings.TrimSuffix(repo, "/")
	return repo
}

func fetchLatestRelease(repo string) (ghRelease, error) {
	var rel ghRelease
	repo = normalizeRepo(repo)
	if repo == "" {
		return rel, fmt.Errorf("не указан GitHub-репозиторий (ник/репо)")
	}
	data, err := httpGetBytes("https://api.github.com/repos/" + repo + "/releases/latest")
	if err != nil {
		return rel, fmt.Errorf("GitHub API: %w", err)
	}
	if err := json.Unmarshal(data, &rel); err != nil {
		return rel, fmt.Errorf("ответ GitHub не разобран: %w", err)
	}
	return rel, nil
}

func parseVer(v string) []int {
	v = strings.TrimSpace(v)
	v = strings.TrimPrefix(strings.TrimPrefix(v, "v"), "V")
	if i := strings.IndexAny(v, "-+ "); i >= 0 {
		v = v[:i]
	}
	parts := strings.Split(v, ".")
	out := make([]int, 0, len(parts))
	for _, p := range parts {
		n, _ := strconv.Atoi(p)
		out = append(out, n)
	}
	return out
}

func isNewerVersion(latest, cur string) bool {
	a, b := parseVer(latest), parseVer(cur)
	n := len(a)
	if len(b) > n {
		n = len(b)
	}
	for i := 0; i < n; i++ {
		av, bv := 0, 0
		if i < len(a) {
			av = a[i]
		}
		if i < len(b) {
			bv = b[i]
		}
		if av != bv {
			return av > bv
		}
	}
	return false
}

func (u *UI) startUpdateCheck(silent bool) {
	u.updMu.Lock()
	if u.updChecking || u.updating {
		u.updMu.Unlock()
		return
	}
	repo := strings.TrimSpace(string(u.repoBuf))
	if repo == "" {
		repo = strings.TrimSpace(u.cfg.Repo)
	}
	if repo == "" {
		repo = defaultRepo
	}
	u.updChecking = true
	u.updErr = false
	if !silent {
		u.updStatus = "Проверка обновлений..."
	}
	u.updMu.Unlock()
	go func() {
		rel, err := fetchLatestRelease(repo)
		u.updMu.Lock()
		defer u.updMu.Unlock()
		u.updChecking = false
		if err != nil {
			if !silent {
				u.updErr = true
				u.updStatus = "Не удалось проверить: " + err.Error()
			}
			return
		}
		latest := strings.TrimPrefix(strings.TrimPrefix(rel.TagName, "v"), "V")
		u.updVersion = latest
		u.updNotes = rel.Body
		u.updAssets = append([]ghAsset(nil), rel.Assets...)
		if isNewerVersion(latest, launcherVersion) {
			u.updAvail = true
			u.updErr = false
			u.updStatus = "Доступно обновление v" + latest + " (установлена v" + launcherVersion + ")"
		} else {
			u.updAvail = false
			u.updErr = false
			u.updStatus = "У вас последняя версия (v" + launcherVersion + ")"
		}
	}()
}

func (u *UI) startUpdateApply() {
	u.updMu.Lock()
	if u.updating || u.updChecking {
		u.updMu.Unlock()
		return
	}
	if !u.updAvail {
		u.updStatus = "Обновлений нет — нажмите «ПРОВЕРИТЬ ОБНОВЛЕНИЯ»"
		u.updErr = true
		u.updMu.Unlock()
		return
	}
	assets := append([]ghAsset(nil), u.updAssets...)
	u.updating = true
	u.updProgress = 0
	u.updStatus = "Скачивание обновления..."
	u.updErr = false
	u.updMu.Unlock()
	go func() {
		restart, err := u.applyUpdate(assets)
		if err != nil {
			u.updMu.Lock()
			u.updating = false
			u.updErr = true
			u.updStatus = "Ошибка обновления: " + err.Error()
			u.updMu.Unlock()
			return
		}
		if restart {
			os.Exit(0)
		}
		u.updMu.Lock()
		u.updating = false
		u.updAvail = false
		u.updStatus = "Клиент обновлён до v" + u.updVersion + " — перезапустите лаунчер"
		u.updMu.Unlock()
	}()
}

func hashFromDigest(d string) (kind, hash string) {
	if strings.HasPrefix(d, "sha256:") {
		return "sha256", strings.TrimPrefix(d, "sha256:")
	}
	return "", ""
}

func (u *UI) applyUpdate(assets []ghAsset) (bool, error) {
	prog := func(p float32, st string) {
		u.updMu.Lock()
		u.updProgress = p
		u.updStatus = st
		u.updMu.Unlock()
	}

	// 1. Клиент (jar) — в mods и в локальный фолбэк рядом с exe
	jarIdx := -1
	for i, a := range assets {
		n := strings.ToLower(a.Name)
		if strings.HasSuffix(n, ".jar") && strings.Contains(n, "mukhosransk") {
			jarIdx = i
			break
		}
	}
	if jarIdx < 0 {
		for i, a := range assets {
			if strings.HasSuffix(strings.ToLower(a.Name), ".jar") {
				jarIdx = i
				break
			}
		}
	}
	if jarIdx >= 0 {
		a := assets[jarIdx]
		prog(0.1, "Скачивание клиента: "+a.Name)
		tmp := filepath.Join(os.TempDir(), a.Name)
		kind, hash := hashFromDigest(a.Digest)
		if err := downloadFile(a.URL, tmp, hash, kind); err != nil {
			return false, fmt.Errorf("клиент %s: %w", a.Name, err)
		}
		_ = os.MkdirAll(u.cfg.modsDir(), 0o755)
		if err := copyFile(tmp, filepath.Join(u.cfg.modsDir(), "mukhosransk.jar")); err != nil {
			return false, err
		}
		_ = copyFile(tmp, filepath.Join(exeDir(), "mukhosransk-"+launcherVersion+".jar"))
		_ = os.Remove(tmp)
	}

	// 2. Лаунчер (exe) — самообновление через --apply-update
	exeIdx := -1
	for i, a := range assets {
		n := strings.ToLower(a.Name)
		if strings.HasSuffix(n, ".exe") && !strings.Contains(n, "setup") && !strings.Contains(n, "install") &&
			(strings.Contains(n, "mukhosransk") || strings.Contains(n, "realvisuals")) {
			exeIdx = i
			break
		}
	}
	if exeIdx >= 0 {
		a := assets[exeIdx]
		prog(0.55, "Скачивание лаунчера: "+a.Name)
		newPath := filepath.Join(exeDir(), "MukhosranskLauncher.new.exe")
		kind, hash := hashFromDigest(a.Digest)
		if err := downloadFile(a.URL, newPath, hash, kind); err != nil {
			return false, fmt.Errorf("лаунчер %s: %w", a.Name, err)
		}
		cur, err := os.Executable()
		if err != nil {
			return false, err
		}
		prog(0.95, "Запуск обновления...")
		cmd := exec.Command(newPath, "--apply-update", newPath, cur, strconv.Itoa(os.Getpid()))
		if err := cmd.Start(); err != nil {
			return false, err
		}
		return true, nil
	}
	return false, nil
}

// runApplyUpdate — режим нового exe: дождаться выхода старого процесса, подменить его и запустить.
func runApplyUpdate(newPath, curPath string, pid int) {
	if p, err := os.FindProcess(pid); err == nil {
		done := make(chan struct{})
		go func() {
			_, _ = p.Wait()
			close(done)
		}()
		select {
		case <-done:
		case <-time.After(20 * time.Second):
		}
	}
	time.Sleep(500 * time.Millisecond)
	for i := 0; i < 60; i++ {
		if err := os.Rename(newPath, curPath); err == nil {
			break
		}
		if err := copyFile(newPath, curPath); err == nil {
			_ = os.Remove(newPath)
			break
		}
		time.Sleep(250 * time.Millisecond)
	}
	_ = exec.Command(curPath).Start()
}
