package main

import (
	"crypto/md5"
	"errors"
	"fmt"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"sort"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

// Engine выполняет всю работу лаунчера: скачивание Minecraft/Fabric/клиента и запуск игры.
type Engine struct {
	cfg *Config

	mu       sync.Mutex
	running  bool
	stage    string
	fraction float64
	logs     []string
	launcher string // путь к javaw.exe для информации
	gamePid  int    // PID запущенной игры (javaw)
	userStop atomic.Bool
}

// killPid завершает процесс по PID вместе с дочерними (taskkill /T /F).
func killPid(pid int) {
	if pid <= 0 {
		return
	}
	c := exec.Command("taskkill", "/PID", strconv.Itoa(pid), "/T", "/F")
	_ = c.Run()
}

// KillGame принудительно завершает процесс игры, запущенный лаунчером.
func (e *Engine) KillGame() bool {
	e.mu.Lock()
	pid := e.gamePid
	e.gamePid = 0
	e.mu.Unlock()
	if pid <= 0 {
		return false
	}
	e.userStop.Store(true)
	killPid(pid)
	e.logf("Процесс игры (PID %d) завершён принудительно.", pid)
	e.setStage("Игра остановлена (процесс убит)", 0)
	return true
}

// Cancel прерывает загрузку/запуск и убивает игру, если она запущена.
func (e *Engine) Cancel() {
	e.userStop.Store(true)
	abortDownloads.Store(true)
	killed := e.KillGame()
	e.mu.Lock()
	running := e.running
	e.mu.Unlock()
	if running {
		e.logf("Загрузка/запуск прерваны пользователем.")
		e.setStage("Отменено пользователем", 0)
	} else if !killed {
		e.logf("Сейчас нечего останавливать: игра не запущена и загрузка не идёт.")
	}
}

func NewEngine(cfg *Config) *Engine {
	return &Engine{cfg: cfg, stage: "Готов к запуску", logs: make([]string, 0, 64)}
}

func (e *Engine) logf(format string, args ...any) {
	line := "[" + time.Now().Format("15:04:05") + "] " + fmt.Sprintf(format, args...)
	e.mu.Lock()
	e.logs = append(e.logs, line)
	if len(e.logs) > 200 {
		e.logs = e.logs[len(e.logs)-200:]
	}
	e.mu.Unlock()
}

func (e *Engine) setStage(stage string, fraction float64) {
	e.mu.Lock()
	e.stage = stage
	e.fraction = fraction
	e.mu.Unlock()
}

func (e *Engine) status() (running bool, stage string, fraction float64, logs []string) {
	e.mu.Lock()
	defer e.mu.Unlock()
	cp := make([]string, len(e.logs))
	copy(cp, e.logs)
	return e.running, e.stage, e.fraction, cp
}

// Play запускает подготовку и игру в фоне. Повторный вызов во время работы игнорируется.
// Если игра падает — лаунчер анализирует лог, автоматически чинит типовые причины
// (нативы, битые jar, упавший мод, дубли) и один раз перезапускает игру.
func (e *Engine) Play() {
	e.PlayMode(true)
}

// PlayMode запускает игру: withClient=true — с визуальным клиентом, false — без него (ванильный Fabric).
func (e *Engine) PlayMode(withClient bool) {
	e.mu.Lock()
	if e.running {
		e.mu.Unlock()
		return
	}
	e.running = true
	e.mu.Unlock()
	go func() {
		if withClient {
			e.restoreClientJar()
		} else {
			e.disableClientJar()
		}
		defer func() {
			e.restoreClientJar()
			e.mu.Lock()
			e.running = false
			e.mu.Unlock()
		}()
		abortDownloads.Store(false)
		e.userStop.Store(false)
		for attempt := 0; attempt < 2; attempt++ {
			cmd, err := e.startGame(withClient)
			if err != nil {
				if abortDownloads.Load() || e.userStop.Load() {
					e.userStop.Store(false)
					abortDownloads.Store(false)
					e.logf("Операция отменена пользователем.")
					e.setStage("Готов к запуску", 0)
					return
				}
				e.logf("ОШИБКА: %v", err)
				e.setStage("Ошибка: "+err.Error(), 0)
				return
			}
			werr := cmd.Wait()
			if e.userStop.Load() {
				e.userStop.Store(false)
				e.mu.Lock()
				e.gamePid = 0
				e.mu.Unlock()
				e.logf("Игра закрыта пользователем.")
				e.setStage("Готов к запуску", 0)
				return
			}
			code := 0
			if werr != nil {
				var ee *exec.ExitError
				if errors.As(werr, &ee) {
					code = ee.ExitCode()
				} else {
					code = -1
				}
			}
			if code == 0 {
				e.logf("Игра закрыта.")
				e.setStage("Готов к запуску", 0)
				return
			}
			e.logf("Игра завершилась с ошибкой (код %d). Анализирую logs/latest.log...", code)
			e.setStage("Анализ ошибки и автоисправление...", 0.5)
			actions := e.diagnoseAndRepair()
			for _, a := range actions {
				e.logf("Автоисправление: %s", a)
			}
			if len(actions) > 0 && attempt == 0 {
				e.logf("Перезапуск игры после автоисправления...")
				e.setStage("Перезапуск после автоисправления...", 0.7)
				continue
			}
			if len(actions) == 0 {
				e.logf("Автоматически исправить не удалось — открой logs/latest.log в игровой папке.")
			}
			e.setStage(fmt.Sprintf("Ошибка запуска (код %d) — см. лог", code), 0)
			return
		}
	}()
}

func (e *Engine) startGame(withClient bool) (*exec.Cmd, error) {
	cfg := e.cfg
	mc := cfg.MCVersion
	if mc == "" {
		mc = defaultMCVersion
	}
	e.logf("=== %s (%s) — Launcher %s | Minecraft %s | Fabric ===", appNameCyr, appNameEn, launcherVersion, mc)
	e.logf("Игровая папка: %s", cfg.GameDir)
	for _, dir := range []string{cfg.GameDir, cfg.modsDir(), cfg.customModulesDir()} {
		if err := os.MkdirAll(dir, 0o755); err != nil {
			return nil, fmt.Errorf("не удалось создать папку %s: %w", dir, err)
		}
	}
	// проверка и автоочистка дублей модов (например, двух fabric-api)
	e.sanitizeMods()

	// 1. Версия Minecraft
	e.setStage("Получение данных о версии Minecraft "+mc, 0.02)
	vj, err := e.ensureVersionJSON(mc)
	if err != nil {
		return nil, err
	}

	// 2. Клиент и библиотеки (с проверкой SHA-1 и автоперекачкой повреждённых файлов)
	e.setStage("Проверка и скачивание клиента Minecraft", 0.05)
	clientJar := filepath.Join(cfg.GameDir, "versions", mc, mc+".jar")
	if err := downloadFile(vj.Downloads.Client.URL, clientJar, vj.Downloads.Client.SHA1, "sha1"); err != nil {
		return nil, fmt.Errorf("клиент Minecraft: %w", err)
	}
	classpath, nativesDir, err := e.ensureLibraries(vj.Libraries, true)
	if err != nil {
		return nil, err
	}
	classpath = append([]string{clientJar}, classpath...)

	// 3. Ресурсы (assets)
	if err := e.ensureAssets(vj); err != nil {
		return nil, err
	}

	// 4. Fabric Loader
	e.setStage("Установка Fabric Loader", 0.72)
	fp, err := e.ensureFabric(mc)
	if err != nil {
		return nil, err
	}
	fabricCp, fabricNatives, err := e.ensureLibraries(fp.Libraries, false)
	if err != nil {
		return nil, err
	}
	classpath = append(classpath, fabricCp...)
	if fabricNatives != "" {
		nativesDir = fabricNatives
	}

	// 5. Fabric API и клиент «Мухосранск» + кастомные модули из релиза GitHub
	e.setStage("Установка Fabric API", 0.80)
	if err := e.ensureFabricAPI(mc); err != nil {
		e.logf("ВНИМАНИЕ: Fabric API не установлен автоматически: %v", err)
	}
	if withClient {
		e.setStage("Обновление клиента «Мухосранск»", 0.84)
		e.syncReleaseArtifacts()
	} else {
		e.logf("Режим без визуального клиента: обновление и загрузка mukhosransk.jar пропущены.")
	}

	// 6. Java и запуск
	e.setStage("Поиск Java 21+", 0.92)
	javaw, err := e.ensureJava(cfg)
	if err != nil {
		return nil, err
	}
	e.launcher = javaw
	e.logf("Java: %s", javaw)

	nick := strings.TrimSpace(cfg.Nickname)
	if nick == "" {
		nick = "Player"
	}
	ram := cfg.RAMMB
	if ram < minRAM {
		ram = minRAM
	}

	var jvmArgs []string
	// Кастомное оптимизированное JVM-ядро: тюнинг G1GC под Minecraft, быстрый старт и низкие паузы.
	jvmArgs = append(jvmArgs,
		fmt.Sprintf("-Xms%dM", min(ram, 1024)),
		fmt.Sprintf("-Xmx%dM", ram),
		"-XX:+UseG1GC",
		"-XX:+UnlockExperimentalVMOptions",
		"-XX:+ParallelRefProcEnabled",
		"-XX:MaxGCPauseMillis=20",
		"-XX:+DisableExplicitGC",
		"-XX:+AlwaysPreTouch",
		"-XX:G1NewSizePercent=30",
		"-XX:G1MaxNewSizePercent=40",
		"-XX:G1HeapRegionSize=8M",
		"-XX:G1ReservePercent=20",
		"-XX:G1HeapWastePercent=5",
		"-XX:G1MixedGCCountTarget=4",
		"-XX:InitiatingHeapOccupancyPercent=15",
		"-XX:G1MixedGCLiveThresholdPercent=90",
		"-XX:G1RSetUpdatingPauseTimePercent=5",
		"-XX:SurvivorRatio=32",
		"-XX:+PerfDisableSharedMem",
		"-XX:MaxTenuringThreshold=1",
		"-XX:+UseStringDeduplication",
		"-XX:+OptimizeStringConcat",
		"-XX:+UseFastUnorderedTimeStamps",
		"-Dfile.encoding=UTF-8",
		"-Dstdout.encoding=UTF-8",
		"-Dstderr.encoding=UTF-8",
		"-Dminecraft.launcher.brand=MukhosranskClient",
		"-Dminecraft.launcher.version="+launcherVersion,
		"-Dmukhosransk.repo="+normalizeRepo(cfg.Repo),
		"-Djava.library.path="+nativesDir,
	)
	jvmArgs = append(jvmArgs, "-cp", strings.Join(classpath, string(os.PathListSeparator)))
	var gameArgs []string
	gameArgs = append(gameArgs,
		fp.MainClass,
		"--username", nick,
		"--version", mc,
		"--gameDir", cfg.GameDir,
		"--assetsDir", filepath.Join(cfg.GameDir, "assets"),
		"--assetIndex", vj.AssetIndex.ID,
		"--uuid", offlineUUID(nick),
		"--accessToken", "0",
		"--userType", "legacy",
		"--versionType", "Mukhosransk",
	)

	cmd := exec.Command(javaw, append(jvmArgs, gameArgs...)...)
	cmd.Dir = cfg.GameDir
	// подавляем всплывающее окно консоли/ошибок JVM
	cmd.SysProcAttr = hiddenProcAttr()
	e.setStage("Запуск Minecraft...", 0.97)
	e.logf("Запуск: %s %s", fp.MainClass, "--username "+nick)
	if err := cmd.Start(); err != nil {
		return nil, fmt.Errorf("не удалось запустить игру: %w", err)
	}
	// Запоминаем PID игры (для кнопки «СТОП / убить игру») и подменяем иконку окна на логотип клиента
	if cmd.Process != nil {
		e.mu.Lock()
		e.gamePid = cmd.Process.Pid
		e.mu.Unlock()
		go watchGameWindowIcon(cmd.Process.Pid)
	}
	e.setStage("Minecraft запущен", 1.0)
	// ожидание процесса и авторемонт после падения выполняются в Play()
	return cmd, nil
}

func (e *Engine) ensureVersionJSON(mc string) (*versionJSON, error) {
	cfg := e.cfg
	path := filepath.Join(cfg.GameDir, "versions", mc, mc+".json")
	if data, err := os.ReadFile(path); err == nil {
		var vj versionJSON
		if jsonUnmarshal(data, &vj) == nil && vj.ID == mc && vj.Downloads.Client.URL != "" {
			return &vj, nil
		}
	}
	data, err := httpGetBytes(mojangManifestURL)
	if err != nil {
		return nil, fmt.Errorf("не удалось получить список версий Mojang (нет интернета?): %w", err)
	}
	var man versionManifest
	if err := parseJSON(data, &man, "version_manifest_v2.json"); err != nil {
		return nil, err
	}
	url := ""
	for _, v := range man.Versions {
		if v.ID == mc {
			url = v.URL
			break
		}
	}
	if url == "" {
		return nil, fmt.Errorf("версия Minecraft %s не найдена у Mojang", mc)
	}
	vdata, err := httpGetBytes(url)
	if err != nil {
		return nil, err
	}
	var vj versionJSON
	if err := parseJSON(vdata, &vj, "version json "+mc); err != nil {
		return nil, err
	}
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		return nil, err
	}
	if err := os.WriteFile(path, vdata, 0o644); err != nil {
		return nil, err
	}
	return &vj, nil
}

// ensureLibraries скачивает разрешённые для Windows библиотеки и нативные jar.
// В 1.21.11 нативы LWJGL поставляются отдельными jar-файлами (*-natives-windows.jar)
// с DLL внутри windows/x64/org/lwjgl/*.dll: LWJGL ищет их как ресурсы classpath,
// поэтому такие jar обязаны быть в classpath (как в официальном лаунчере).
// Дополнительно x64-DLL распаковываются в natives/ для java.library.path.
func (e *Engine) ensureLibraries(libs []library, cleanNatives bool) ([]string, string, error) {
	cfg := e.cfg
	libRoot := filepath.Join(cfg.GameDir, "libraries")
	nativesDir := filepath.Join(cfg.GameDir, "versions", cfg.MCVersion, "natives")
	if err := os.MkdirAll(nativesDir, 0o755); err != nil {
		return nil, "", err
	}
	if cleanNatives {
		// чистим старые DLL (могли остаться от arm64/x86 или прошлых версий)
		if entries, err := os.ReadDir(nativesDir); err == nil {
			for _, ent := range entries {
				if !ent.IsDir() {
					_ = os.Remove(filepath.Join(nativesDir, ent.Name()))
				}
			}
		}
	}
	var cp []string
	seen := map[string]bool{}
	total := len(libs)
	addCP := func(dest string) {
		if !seen[dest] {
			cp = append(cp, dest)
		}
	}
	for i, l := range libs {
		if !rulesAllow(l.Rules) {
			continue
		}
		path, url, sha1 := resolveArtifact(l)
		if path == "" || url == "" {
			continue
		}
		lowPath := strings.ToLower(path)

		// --- Нативные библиотеки нового формата: classifier в самом artifact path ---
		// Пример: org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3-natives-windows.jar
		if strings.Contains(lowPath, "-natives-") {
			// Берём только windows x64: arm64/x86 и другие ОС пропускаем,
			// иначе их DLL перезапишут x64-версию в natives/.
			if !strings.HasSuffix(lowPath, "-natives-windows.jar") {
				continue
			}
			dest := filepath.Join(libRoot, filepath.FromSlash(path))
			if err := downloadFile(url, dest, sha1, "sha1"); err != nil {
				return nil, "", fmt.Errorf("нативная библиотека %s: %w", l.Name, err)
			}
			// jar идёт в classpath (LWJGL сам достанет windows/x64/... ресурс)
			addCP(dest)
			// и распаковываем x64-DLL в natives/ как fallback для java.library.path
			_ = extractNatives(dest, nativesDir, l.Extract.Exclude)
			continue
		}

		dest := filepath.Join(libRoot, filepath.FromSlash(path))
		if !seen[dest] {
			if err := downloadFile(url, dest, sha1, "sha1"); err != nil {
				return nil, "", fmt.Errorf("библиотека %s: %w", l.Name, err)
			}
			seen[dest] = true
		}

		// --- Нативные библиотеки старого формата: поле natives + classifiers ---
		if l.Natives != nil {
			if nativeKey := l.Natives["windows"]; nativeKey != "" {
				if art, ok := l.Downloads.Classifiers[nativeKey]; ok && art.URL != "" {
					nativeJar := filepath.Join(libRoot, filepath.FromSlash(art.Path))
					if err := downloadFile(art.URL, nativeJar, art.SHA1, "sha1"); err != nil {
						return nil, "", fmt.Errorf("нативная библиотека %s: %w", l.Name, err)
					}
					_ = extractNatives(nativeJar, nativesDir, l.Extract.Exclude)
				}
				// jar с классификатором содержит только DLL и в classpath не нужен
				continue
			}
		}

		cp = append(cp, dest)
		if total > 0 {
			e.setStage("Скачивание библиотек ("+strconv.Itoa(i+1)+"/"+strconv.Itoa(total)+")", 0.06+0.14*float64(i)/float64(total))
		}
	}
	return cp, nativesDir, nil
}

func extractNatives(jarPath, destDir string, exclude []string) error {
	return unzipFiltered(jarPath, destDir, exclude, func(name string) bool {
		low := strings.ToLower(name)
		if strings.HasSuffix(low, ".dll") {
			return true
		}
		return false
	})
}

func (e *Engine) ensureAssets(vj *versionJSON) error {
	cfg := e.cfg
	assetsDir := filepath.Join(cfg.GameDir, "assets")
	indexPath := filepath.Join(assetsDir, "indexes", vj.AssetIndex.ID+".json")
	if err := downloadFile(vj.AssetIndex.URL, indexPath, vj.AssetIndex.SHA1, "sha1"); err != nil {
		return fmt.Errorf("asset index: %w", err)
	}
	data, err := os.ReadFile(indexPath)
	if err != nil {
		return err
	}
	var idx assetIndex
	if err := parseJSON(data, &idx, "asset index"); err != nil {
		return err
	}
	type job struct {
		hash string
		size int64
	}
	jobs := make(chan job, 256)
	var wg sync.WaitGroup
	var mu sync.Mutex
	var firstErr error
	var done int64
	total := len(idx.Objects)
	workers := 8
	for w := 0; w < workers; w++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			for j := range jobs {
				if len(j.hash) < 2 {
					continue
				}
				dest := filepath.Join(assetsDir, "objects", j.hash[:2], j.hash)
				if st, err := os.Stat(dest); err == nil && st.Size() == j.size {
					continue
				}
				url := "https://resources.download.minecraft.net/" + j.hash[:2] + "/" + j.hash
				if err := downloadFile(url, dest, j.hash, "sha1"); err != nil {
					mu.Lock()
					if firstErr == nil {
						firstErr = err
					}
					mu.Unlock()
				}
				n := 0
				mu.Lock()
				done++
				n = int(done)
				mu.Unlock()
				if n%50 == 0 || n == total {
					frac := 0.20 + 0.50*float64(n)/float64(max(total, 1))
					e.setStage(fmt.Sprintf("Скачивание ресурсов (%d/%d)", n, total), frac)
				}
			}
		}()
	}
	for _, obj := range idx.Objects {
		jobs <- job{obj.Hash, obj.Size}
	}
	close(jobs)
	wg.Wait()
	if firstErr != nil {
		return fmt.Errorf("ресурсы: %w", firstErr)
	}
	return nil
}

func (e *Engine) ensureFabric(mc string) (*fabricProfile, error) {
	cfg := e.cfg
	// список загрузчиков
	data, err := httpGetBytes(fabricMetaBase + "/versions/loader/" + mc)
	if err != nil {
		return nil, fmt.Errorf("Fabric meta: %w", err)
	}
	var loaders []fabricLoaderEntry
	if err := parseJSON(data, &loaders, "fabric loader list"); err != nil {
		return nil, err
	}
	if len(loaders) == 0 {
		return nil, fmt.Errorf("Fabric Loader не найден для Minecraft %s", mc)
	}
	loaderVer := ""
	for _, l := range loaders {
		if l.Loader.Stable {
			loaderVer = l.Loader.Version
			break
		}
	}
	if loaderVer == "" {
		loaderVer = loaders[0].Loader.Version
	}
	profURL := fmt.Sprintf("%s/versions/loader/%s/%s/profile/json", fabricMetaBase, mc, loaderVer)
	pdata, err := httpGetBytes(profURL)
	if err != nil {
		return nil, fmt.Errorf("Fabric profile: %w", err)
	}
	var fp fabricProfile
	if err := parseJSON(pdata, &fp, "fabric profile"); err != nil {
		return nil, err
	}
	// сохраняем профиль рядом с версией
	dir := filepath.Join(cfg.GameDir, "versions", fp.ID)
	_ = os.MkdirAll(dir, 0o755)
	_ = os.WriteFile(filepath.Join(dir, fp.ID+".json"), pdata, 0o644)
	e.logf("Fabric Loader %s (профиль %s)", loaderVer, fp.ID)
	return &fp, nil
}

// ensureFabricAPI скачивает Fabric API для нужной версии Minecraft с Modrinth в mods/fabric-api.jar.
func (e *Engine) ensureFabricAPI(mc string) error {
	cfg := e.cfg
	url := fmt.Sprintf("https://api.modrinth.com/v2/project/fabric-api/version?game_versions=%%5B%%22%s%%22%%5D&loaders=%%5B%%22fabric%%22%%5D", mc)
	data, err := httpGetBytes(url)
	if err != nil {
		return err
	}
	var versions []struct {
		VersionNumber string `json:"version_number"`
		Files         []struct {
			URL      string            `json:"url"`
			Filename string            `json:"filename"`
			Hashes   map[string]string `json:"hashes"`
		} `json:"files"`
	}
	if err := parseJSON(data, &versions, "modrinth fabric-api"); err != nil {
		return err
	}
	if len(versions) == 0 || len(versions[0].Files) == 0 {
		return fmt.Errorf("Fabric API для Minecraft %s не найден на Modrinth", mc)
	}
	f := versions[0].Files[0]
	dest := filepath.Join(cfg.modsDir(), "fabric-api.jar")
	if err := downloadFile(f.URL, dest, f.Hashes["sha1"], "sha1"); err != nil {
		return err
	}
	e.logf("Fabric API %s установлен в mods/fabric-api.jar", versions[0].VersionNumber)
	return nil
}

// syncReleaseArtifacts скачивает realvisuals jar и кастомные модули из релиза GitHub.
func (e *Engine) syncReleaseArtifacts() {
	cfg := e.cfg
	manifestURL := cfg.manifestURL()
	type rfile struct {
		Name   string `json:"name"`
		URL    string `json:"url"`
		SHA256 string `json:"sha256"`
	}
	type rmanifest struct {
		Version string  `json:"version"`
		Jar     *rfile  `json:"jar"`
		Modules []rfile `json:"modules"`
	}
	clientJar := filepath.Join(cfg.modsDir(), "mukhosransk.jar")

	ok := false
	if manifestURL == "" {
		// GitHub-репозиторий не подключён — используем локальный клиентский jar
	} else if data, err := httpGetBytes(manifestURL); err == nil {
		var m rmanifest
		if err := parseJSON(data, &m, "version.json"); err == nil {
			if m.Jar != nil && m.Jar.URL != "" {
				if err := downloadFile(m.Jar.URL, clientJar, m.Jar.SHA256, "sha256"); err != nil {
					e.logf("Не удалось скачать клиент из релиза: %v", err)
				} else {
					e.logf("Клиент «Мухосранск» %s установлен в mods/mukhosransk.jar", m.Version)
					ok = true
				}
			}
			for _, mod := range m.Modules {
				if mod.URL == "" {
					continue
				}
				name := mod.Name
				if name == "" {
					name = filepath.Base(strings.Split(mod.URL, "?")[0])
				}
				if !strings.HasSuffix(strings.ToLower(name), ".jar") {
					name += ".jar"
				}
				dest := filepath.Join(cfg.customModulesDir(), name)
				if err := downloadFile(mod.URL, dest, mod.SHA256, "sha256"); err != nil {
					e.logf("Модуль %s не скачан: %v", name, err)
				} else {
					e.logf("Кастомный модуль %s установлен", name)
				}
			}
		}
	} else {
		e.logf("Манифест релиза недоступен (%s): %v", manifestURL, err)
	}
	if ok {
		return
	}
	// Офлайн-фолбэк: локально собранный jar рядом с exe (mukhosransk-*.jar / mukhosransk.jar, старые имена — тоже)
	candidates := []string{
		filepath.Join(exeDir(), "mukhosransk.jar"),
		filepath.Join(exeDir(), "mukhosransk-"+launcherVersion+".jar"),
		filepath.Join(exeDir(), "dist", "mukhosransk-"+launcherVersion+".jar"),
		filepath.Join(exeDir(), "dist", "mukhosransk.jar"),
		filepath.Join(exeDir(), "realvisuals-1.0.0.jar"),
		filepath.Join(exeDir(), "dist", "realvisuals-1.0.0.jar"),
	}
	for _, c := range candidates {
		if st, err := os.Stat(c); err == nil && !st.IsDir() {
			if err := copyFile(c, clientJar); err == nil {
				e.logf("Клиент установлен из локального файла: %s", c)
				return
			}
		}
	}
	// Встроенная в лаунчер копия клиента — сетап самодостаточен, докачивать jar не нужно.
	if len(embeddedClientJar) > 0 {
		if got, err := fileHash(clientJar, "sha256"); err == nil && strings.EqualFold(got, embeddedClientJarSHA) {
			e.logf("Клиент «Мухосранск» уже установлен (mods/mukhosransk.jar)")
			return
		}
		if err := os.MkdirAll(filepath.Dir(clientJar), 0o755); err == nil {
			tmp := clientJar + ".tmp"
			if werr := os.WriteFile(tmp, embeddedClientJar, 0o644); werr == nil {
				if rerr := os.Rename(tmp, clientJar); rerr == nil {
					e.logf("Клиент «Мухосранск» установлен из встроенной копии")
					return
				}
			}
		}
	}
	if _, err := os.Stat(clientJar); err == nil {
		e.logf("Используется уже установленный mods/mukhosransk.jar")
		return
	}
	e.logf("ВНИМАНИЕ: клиент «Мухосранск» не найден. Укажите repo в launcher.json или положите mukhosransk.jar рядом с exe.")
}

func (e *Engine) clientJarPath() string {
	return filepath.Join(e.cfg.modsDir(), "mukhosransk.jar")
}

func (e *Engine) disableClientJar() {
	src := e.clientJarPath()
	dst := src + ".without-client"
	if _, err := os.Stat(src); err == nil {
		_ = os.Remove(dst)
		if err := os.Rename(src, dst); err != nil {
			e.logf("Не удалось временно отключить клиент для ванильного запуска: %v", err)
		} else {
			e.logf("Визуальный клиент временно отключён на время ванильного запуска.")
		}
	}
}

func (e *Engine) restoreClientJar() {
	src := e.clientJarPath()
	dst := src + ".without-client"
	if _, err := os.Stat(dst); err == nil {
		if _, err := os.Stat(src); err == nil {
			_ = os.Remove(dst)
		} else if err := os.Rename(dst, src); err != nil {
			e.logf("Не удалось вернуть mukhosransk.jar: %v", err)
		}
	}
}

func min(a, b int) int {
	if a < b {
		return a
	}
	return b
}
func max(a, b int) int {
	if a > b {
		return a
	}
	return b
}

func copyFile(src, dst string) error {
	in, err := os.Open(src)
	if err != nil {
		return err
	}
	defer in.Close()
	if err := os.MkdirAll(filepath.Dir(dst), 0o755); err != nil {
		return err
	}
	tmp := dst + ".tmp"
	out, err := os.Create(tmp)
	if err != nil {
		return err
	}
	if _, err := io.Copy(out, in); err != nil {
		out.Close()
		os.Remove(tmp)
		return err
	}
	if err := out.Close(); err != nil {
		os.Remove(tmp)
		return err
	}
	return os.Rename(tmp, dst)
}

// offlineUUID — UUID v3 от "OfflinePlayer:<ник>" (как в ванильном оффлайн-режиме).
func offlineUUID(name string) string {
	sum := md5.Sum([]byte("OfflinePlayer:" + name))
	sum[6] = (sum[6] & 0x0f) | 0x30
	sum[8] = (sum[8] & 0x3f) | 0x80
	return fmt.Sprintf("%x-%x-%x-%x-%x", sum[0:4], sum[4:6], sum[6:8], sum[8:10], sum[10:16])
}

var javaVersionRe = regexp.MustCompile(`version "(\d+)(?:\.(\d+))?`)

func javaMajor(exe string) int {
	javaExe := filepath.Join(filepath.Dir(exe), "java.exe")
	if _, err := os.Stat(javaExe); err != nil {
		javaExe = exe
	}
	cmd := exec.Command(javaExe, "-version")
	cmd.SysProcAttr = hiddenProcAttr()
	out, err := cmd.CombinedOutput()
	if err != nil {
		return 0
	}
	m := javaVersionRe.FindSubmatch(out)
	if len(m) < 2 {
		return 0
	}
	major, _ := strconv.Atoi(string(m[1]))
	if major == 1 && len(m) > 2 {
		major, _ = strconv.Atoi(string(m[2]))
	}
	return major
}

// findJava ищет javaw.exe с Java 21+.
func findJava(cfg *Config) (string, error) {
	if cfg.JavaPath != "" {
		if _, err := os.Stat(cfg.JavaPath); err == nil {
			return cfg.JavaPath, nil
		}
	}
	var candidates []string
	if jh := os.Getenv("JAVA_HOME"); jh != "" {
		candidates = append(candidates, filepath.Join(jh, "bin", "javaw.exe"))
	}
	if p, err := exec.LookPath("javaw.exe"); err == nil {
		candidates = append(candidates, p)
	}
	patterns := []string{
		filepath.Join(os.Getenv("ProgramFiles"), "Java", "*", "bin", "javaw.exe"),
		filepath.Join(os.Getenv("ProgramFiles"), "Eclipse Adoptium", "*", "bin", "javaw.exe"),
		filepath.Join(os.Getenv("ProgramFiles"), "Microsoft", "jdk*", "bin", "javaw.exe"),
		filepath.Join(os.Getenv("ProgramFiles"), "BellSoft", "*", "bin", "javaw.exe"),
		filepath.Join(os.Getenv("ProgramFiles"), "Zulu", "*", "bin", "javaw.exe"),
		filepath.Join(os.Getenv("LOCALAPPDATA"), "Programs", "Eclipse Adoptium", "*", "bin", "javaw.exe"),
		filepath.Join(os.Getenv("APPDATA"), ".minecraft", "runtime", "*", "*", "bin", "javaw.exe"),
		filepath.Join(cfg.GameDir, "runtime", "*", "*", "bin", "javaw.exe"),
	}
	for _, pat := range patterns {
		matches, _ := filepath.Glob(pat)
		sort.Sort(sort.Reverse(sort.StringSlice(matches)))
		candidates = append(candidates, matches...)
	}
	seen := map[string]bool{}
	var fallback string
	for _, c := range candidates {
		if c == "" || seen[c] {
			continue
		}
		seen[c] = true
		if _, err := os.Stat(c); err != nil {
			continue
		}
		if major := javaMajor(c); major >= 21 {
			// предпочитаем JDK (рядом есть javac.exe) — он нужен для компиляции .java-модулей
			if _, jerr := os.Stat(filepath.Join(filepath.Dir(c), "javac.exe")); jerr == nil {
				return c, nil
			}
			if fallback == "" {
				fallback = c
			}
		}
	}
	if fallback != "" {
		return fallback, nil
	}
	return "", fmt.Errorf("не найдена Java 21+. Установите JDK 21 (например, Adoptium Temurin 21) или укажите javaPath в launcher.json")
}

func jsonUnmarshal(data []byte, v any) error {
	return parseJSON(data, v, "json")
}
