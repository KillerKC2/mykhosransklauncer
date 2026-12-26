package main

import (
	"archive/zip"
	"encoding/json"
	"io"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strconv"
	"strings"
)

// modJarInfo — сведения о Fabric-моде, прочитанные из fabric.mod.json внутри jar.
type modJarInfo struct {
	path    string
	id      string
	version string
	name    string
}

func readModInfo(jarPath string) (modJarInfo, bool) {
	zr, err := zip.OpenReader(jarPath)
	if err != nil {
		return modJarInfo{}, false
	}
	defer zr.Close()
	for _, f := range zr.File {
		if f.Name != "fabric.mod.json" {
			continue
		}
		rc, err := f.Open()
		if err != nil {
			return modJarInfo{}, false
		}
		data, err := io.ReadAll(io.LimitReader(rc, 1<<20))
		rc.Close()
		if err != nil {
			return modJarInfo{}, false
		}
		var meta struct {
			ID      string `json:"id"`
			Version string `json:"version"`
			Name    string `json:"name"`
		}
		if json.Unmarshal(data, &meta) != nil || meta.ID == "" {
			return modJarInfo{}, false
		}
		return modJarInfo{path: jarPath, id: meta.ID, version: meta.Version, name: meta.Name}, true
	}
	return modJarInfo{}, false
}

// compareVersions сравнивает версии вида "0.141.7+1.21.11" по числовым частям до '+'/'-'.
func compareVersions(a, b string) int {
	norm := func(v string) []int {
		if i := strings.IndexAny(v, "+-"); i >= 0 {
			v = v[:i]
		}
		parts := strings.Split(v, ".")
		out := make([]int, 0, len(parts))
		for _, p := range parts {
			n, _ := strconv.Atoi(strings.TrimFunc(p, func(r rune) bool { return r < '0' || r > '9' }))
			out = append(out, n)
		}
		return out
	}
	av, bv := norm(a), norm(b)
	for i := 0; i < len(av) || i < len(bv); i++ {
		x, y := 0, 0
		if i < len(av) {
			x = av[i]
		}
		if i < len(bv) {
			y = bv[i]
		}
		if x != y {
			if x > y {
				return 1
			}
			return -1
		}
	}
	return 0
}

func (e *Engine) disabledModsDir() string {
	return filepath.Join(e.cfg.GameDir, "mods-disabled")
}

// moveToDisabled переносит jar в mods-disabled/ (не удаляя), возвращает новый путь.
func (e *Engine) moveToDisabled(path string) string {
	dir := e.disabledModsDir()
	_ = os.MkdirAll(dir, 0o755)
	base := filepath.Base(path)
	dest := filepath.Join(dir, base)
	for i := 1; ; i++ {
		if _, err := os.Stat(dest); os.IsNotExist(err) {
			break
		}
		ext := filepath.Ext(base)
		dest = filepath.Join(dir, strings.TrimSuffix(base, ext)+"-"+strconv.Itoa(i)+ext)
	}
	if err := os.Rename(path, dest); err != nil {
		// если файл занят — пробуем скопировать и удалить
		if cerr := copyFile(path, dest); cerr == nil {
			_ = os.Remove(path)
			return dest
		}
		return ""
	}
	return dest
}

// sanitizeMods ищет дубли модов (одинаковый id в разных jar) и убирает лишние в mods-disabled/.
// Приоритет: mukhosransk.jar (наш клиент) и более новая версия.
func (e *Engine) sanitizeMods() {
	modsDir := e.cfg.modsDir()
	entries, err := os.ReadDir(modsDir)
	if err != nil {
		return
	}
	byID := map[string][]modJarInfo{}
	for _, ent := range entries {
		if ent.IsDir() || !strings.HasSuffix(strings.ToLower(ent.Name()), ".jar") {
			continue
		}
		p := filepath.Join(modsDir, ent.Name())
		info, ok := readModInfo(p)
		if !ok {
			continue
		}
		info.path = p
		byID[info.id] = append(byID[info.id], info)
	}
	for _, list := range byID {
		if len(list) < 2 {
			continue
		}
		sort.SliceStable(list, func(i, j int) bool {
			return compareVersions(list[i].version, list[j].version) > 0
		})
		keep := list[0]
		for _, m := range list {
			if strings.EqualFold(filepath.Base(m.path), "mukhosransk.jar") {
				keep = m
			}
		}
		for _, m := range list {
			if m.path == keep.path {
				continue
			}
			if dest := e.moveToDisabled(m.path); dest != "" {
				e.logf("Автоочистка: дубль мода %s (%s) → %s (оставлен %s %s)",
					filepath.Base(m.path), m.version, filepath.Base(dest), filepath.Base(keep.path), keep.version)
			}
		}
	}
}

var (
	reProvidedBy = regexp.MustCompile(`provided by '([a-zA-Z0-9_\-\.]+)'`)
	reModIdReq   = regexp.MustCompile(`Mod '?([a-zA-Z0-9_\-]+)'? (?:is not compatible|requires)`)
	reJarPath    = regexp.MustCompile(`(?i)([a-z]:[\\/][^"'\s\r\n]+?\.jar)`)
)

// findModJarByID ищет jar в mods по id мода.
func (e *Engine) findModJarByID(id string) string {
	entries, err := os.ReadDir(e.cfg.modsDir())
	if err != nil {
		return ""
	}
	for _, ent := range entries {
		if ent.IsDir() || !strings.HasSuffix(strings.ToLower(ent.Name()), ".jar") {
			continue
		}
		p := filepath.Join(e.cfg.modsDir(), ent.Name())
		if info, ok := readModInfo(p); ok && strings.EqualFold(info.id, id) {
			return p
		}
	}
	return ""
}

// clearNativesDir удаляет распакованные DLL из natives/ (при ремонте они будут извлечены заново).
func (e *Engine) clearNativesDir() {
	dir := filepath.Join(e.cfg.GameDir, "versions", e.cfg.MCVersion, "natives")
	if entries, err := os.ReadDir(dir); err == nil {
		for _, ent := range entries {
			if !ent.IsDir() {
				_ = os.Remove(filepath.Join(dir, ent.Name()))
			}
		}
	}
}

// diagnoseAndRepair анализирует latest.log после падения игры, чинит типовые причины
// и возвращает список выполненных действий (пустой список = автоматически починить нечего).
func (e *Engine) diagnoseAndRepair() []string {
	var actions []string
	logPath := filepath.Join(e.cfg.GameDir, "logs", "latest.log")
	data, err := os.ReadFile(logPath)
	if err != nil {
		// самого лога нет — вероятно, игра не смогла стартовать: чистим кэш Fabric и нативы
		e.clearNativesDir()
		_ = os.RemoveAll(filepath.Join(e.cfg.GameDir, ".fabric"))
		actions = append(actions, "лог игры не найден: очищены natives/ и кэш .fabric")
		return actions
	}
	logText := string(data)

	// 1. Проблемы с нативными библиотеками (LWJGL/GLFW/OpenAL и т.п.)
	if strings.Contains(logText, "Failed to locate library") ||
		strings.Contains(logText, "UnsatisfiedLinkError") ||
		strings.Contains(logText, "Could not initialize class org.lwjgl") ||
		strings.Contains(logText, "org.lwjgl.LWJGLException") {
		e.clearNativesDir()
		_ = os.RemoveAll(filepath.Join(e.cfg.GameDir, ".fabric"))
		// удаляем скачанные нативные jar и папку lwjgl, чтобы они перекачались с проверкой SHA-1
		_ = os.RemoveAll(filepath.Join(e.cfg.GameDir, "libraries", "org", "lwjgl"))
		_ = os.RemoveAll(filepath.Join(e.cfg.GameDir, "libraries", "com", "mojang", "jtracy"))
		actions = append(actions, "ошибка нативов LWJGL: очищены natives/, кэш .fabric, нативные jar будут перекачаны")
	}

	// 2. Битые/повреждённые jar-файлы
	if strings.Contains(logText, "Invalid or corrupt jarfile") ||
		strings.Contains(logText, "error in opening zip file") ||
		strings.Contains(logText, "ZipException") {
		seen := map[string]bool{}
		for _, m := range reJarPath.FindAllStringSubmatch(logText, -1) {
			p := filepath.Clean(m[1])
			if seen[p] {
				continue
			}
			seen[p] = true
			if !strings.HasPrefix(strings.ToLower(p), strings.ToLower(e.cfg.GameDir)) {
				continue
			}
			if _, statErr := os.Stat(p); statErr == nil {
				_ = os.Remove(p)
				actions = append(actions, "удалён повреждённый файл "+strings.TrimPrefix(p, e.cfg.GameDir+string(os.PathSeparator))+" (будет скачан заново)")
			}
		}
	}

	// 3. Упавший мод: Fabric пишет "provided by '<modid>'"
	if strings.Contains(logText, "A mod crashed on startup") || strings.Contains(logText, "Could not execute entrypoint stage") {
		for _, m := range reProvidedBy.FindAllStringSubmatch(logText, -1) {
			id := m[1]
			if !isThirdPartyMod(id) {
				continue
			}
			// в сообщении может быть полное имя класса — берём только последний сегмент до точки
			if i := strings.Index(id, "."); i > 0 {
				id = id[:i]
			}
			if jar := e.findModJarByID(id); jar != "" {
				if dest := e.moveToDisabled(jar); dest != "" {
					actions = append(actions, "мод "+filepath.Base(jar)+" крашит запуск → перенесён в mods-disabled/")
				}
			}
		}
		for _, m := range reModIdReq.FindAllStringSubmatch(logText, -1) {
			id := m[1]
			if !isThirdPartyMod(id) {
				continue
			}
			if jar := e.findModJarByID(id); jar != "" {
				if dest := e.moveToDisabled(jar); dest != "" {
					actions = append(actions, "несовместимый мод "+filepath.Base(jar)+" → перенесён в mods-disabled/")
				}
			}
		}
	}

	// 4. Дубли модов (Fabric: "Duplicate mod")
	if strings.Contains(logText, "Duplicate mod") || strings.Contains(logText, "duplicate mod") {
		before := len(actions)
		e.sanitizeMods()
		if len(actions) == before {
			actions = append(actions, "обнаружены дубли модов: выполнена автоочистка mods/")
		}
	}

	return actions
}

// isThirdPartyMod — можно ли автоматически отключать этот мод (наш клиент, Fabric API и ядро не трогаем).
func isThirdPartyMod(id string) bool {
	switch strings.ToLower(id) {
	case "realvisuals", "fabric-api", "fabricloader", "minecraft", "java", "fabric":
		return false
	}
	return true
}
