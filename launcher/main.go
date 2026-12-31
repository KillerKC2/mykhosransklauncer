package main

import (
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strconv"
	"strings"
	"time"
)

const launcherVersion = "2.4.1"

func main() {
	// Режим самообновления: новый exe ждёт выхода старого, подменяет его и запускает заново.
	if len(os.Args) >= 5 && os.Args[1] == "--apply-update" {
		pid, _ := strconv.Atoi(os.Args[4])
		runApplyUpdate(os.Args[2], os.Args[3], pid)
		return
	}
	cfg := loadConfig()
	if len(os.Args) > 1 {
		switch os.Args[1] {
		case "--version", "-v":
			fmt.Printf("%s (%s) — Launcher %s (Minecraft %s, Fabric)\n", appNameCyr, appNameEn, launcherVersion, cfg.MCVersion)
			fmt.Printf("GameDir: %s\n", cfg.GameDir)
			fmt.Printf("Mods: %s\n", cfg.modsDir())
			fmt.Printf("License: %s\n", licensePath())
			fmt.Printf("GitHub: %s\n", cfg.Repo)
			return
		case "--check-update":
			repo := cfg.Repo
			if len(os.Args) > 2 {
				repo = os.Args[2]
			}
			rel, err := fetchLatestRelease(repo)
			if err != nil {
				fmt.Println("Ошибка:", err)
				os.Exit(1)
			}
			latest := strings.TrimPrefix(strings.TrimPrefix(rel.TagName, "v"), "V")
			if isNewerVersion(latest, launcherVersion) {
				fmt.Printf("Доступно обновление: v%s (установлена v%s)\n", latest, launcherVersion)
			} else {
				fmt.Printf("Установлена последняя версия v%s (последний релиз: v%s)\n", launcherVersion, latest)
			}
			for _, a := range rel.Assets {
				fmt.Printf("  - %s (%d байт)\n", a.Name, a.Size)
			}
			return
		case "--key":
			if len(os.Args) < 3 {
				fmt.Println("Использование: MukhosranskLauncher.exe --key <КЛЮЧ>")
				os.Exit(2)
			}
			lic, err := activateKey(strings.Join(os.Args[2:], ""))
			if err != nil {
				fmt.Println("Ошибка активации:", err)
				os.Exit(1)
			}
			if lic.Forever {
				fmt.Printf("Ключ «%s» активирован навсегда · класс: %s (ID %s)\n", lic.Key, roleDisplayName(lic.Role), lic.ID)
			} else {
				fmt.Printf("Ключ активирован. Класс: %s. Действует до %s (ID %s)\n", roleDisplayName(lic.Role), lic.Expires.Format("02.01.2006"), lic.ID)
			}
			return
		case "--hwid":
			fmt.Println(machineHWID())
			return
		case "--license":
			lic, err := loadStoredLicense()
			if err != nil {
				fmt.Println("Лицензия не активна:", err)
				os.Exit(1)
			}
			if lic.Forever {
				fmt.Printf("Лицензия активна: навсегда · класс: %s (ID %s)\n", roleDisplayName(lic.Role), lic.ID)
			} else {
				fmt.Printf("Лицензия активна до %s · класс: %s (ID %s)\n", lic.Expires.Format("02.01.2006"), roleDisplayName(lic.Role), lic.ID)
			}
			return
		case "--unbind":
			if err := removeLicense(); err != nil {
				fmt.Println("Ошибка отвязки ключа:", err)
				os.Exit(1)
			}
			fmt.Println("Ключ отвязан (license.dat удалён).")
			return
		case "--search":
			if len(os.Args) < 4 {
				fmt.Println("Использование: --search <modrinth|curseforge> <запрос>")
				os.Exit(2)
			}
			src := strings.ToLower(os.Args[2])
			query := strings.Join(os.Args[3:], " ")
			var res []modEntry
			var err error
			if src == "curseforge" || src == "cf" {
				res, err = searchCurseForge(query, cfg.MCVersion, 6)
			} else {
				res, err = searchModrinth(query, cfg.MCVersion, 6)
			}
			if err != nil {
				fmt.Println("Ошибка поиска:", err)
				os.Exit(1)
			}
			for i, e := range res {
				fmt.Printf("%d) %s [%s] (%s) загрузок: %d — %s\n", i+1, e.Title, e.ID, e.VersionInfo, e.Downloads, e.Description)
			}
			return
		case "--install":
			if len(os.Args) < 4 {
				fmt.Println("Использование: --install <modrinth|curseforge> <id/slug> [папка]")
				os.Exit(2)
			}
			src := strings.ToLower(os.Args[2])
			id := os.Args[3]
			dir := cfg.modsDir()
			if len(os.Args) > 4 {
				dir = os.Args[4]
			}
			_ = os.MkdirAll(dir, 0o755)
			var name string
			var err error
			if src == "curseforge" || src == "cf" {
				list, lerr := searchCurseForge(id, cfg.MCVersion, 1)
				if lerr != nil {
					err = lerr
				} else if len(list) == 0 {
					err = fmt.Errorf("CurseForge: проект не найден")
				} else {
					name, err = installCurseForge(list[0], dir)
				}
			} else {
				name, err = installModrinth(id, cfg.MCVersion, dir)
			}
			if err != nil {
				fmt.Println("Ошибка установки:", err)
				os.Exit(1)
			}
			fmt.Println("Установлено:", filepath.Join(dir, name))
			return
		case "--get":
			if len(os.Args) < 3 {
				fmt.Println("Использование: --get <ссылка на modrinth.com / curseforge.com / .jar или ID> [папка]")
				os.Exit(2)
			}
			dir := cfg.modsDir()
			ref := os.Args[2]
			if len(os.Args) > 3 {
				dir = os.Args[3]
			} else {
				ref = strings.Join(os.Args[2:], " ")
			}
			_ = os.MkdirAll(dir, 0o755)
			name, err := installFromRef(ref, cfg.MCVersion, dir, sourceModrinth)
			if err != nil {
				fmt.Println("Ошибка установки:", err)
				os.Exit(1)
			}
			fmt.Println("Установлено:", filepath.Join(dir, name))
			return
		case "--top":
			res, err := topModrinth(cfg.MCVersion, 10)
			if err != nil {
				fmt.Println("Ошибка:", err)
				os.Exit(1)
			}
			for i, e := range res {
				fmt.Printf("%d) %s [%s] (%s) загрузок: %d\n", i+1, e.Title, e.ID, e.VersionInfo, e.Downloads)
			}
			return
		case "--open-mods":
			_ = os.MkdirAll(cfg.modsDir(), 0o755)
			_ = exec.Command("explorer.exe", cfg.modsDir()).Start()
			return
		case "--play":
			if _, err := loadStoredLicense(); err != nil {
				fmt.Println("Ошибка: лаунчер не активирован (", err, "). Активируйте: MukhosranskLauncher.exe --key <КЛЮЧ>")
				os.Exit(1)
			}
			noWait := len(os.Args) > 2 && os.Args[2] == "--no-wait"
			eng := NewEngine(cfg)
			eng.Play()
			printed := 0
			for {
				time.Sleep(300 * time.Millisecond)
				running, stage, _, logs := eng.status()
				for ; printed < len(logs); printed++ {
					fmt.Println(logs[printed])
				}
				if !running {
					_, finalStage, _, finalLogs := eng.status()
					for ; printed < len(finalLogs); printed++ {
						fmt.Println(finalLogs[printed])
					}
					fmt.Println("STAGE:", finalStage)
					if strings.HasPrefix(finalStage, "Ошибка") {
						os.Exit(1)
					}
					return
				}
				if noWait && strings.HasPrefix(stage, "Minecraft запущен") {
					return
				}
			}
		}
	}
	eng := NewEngine(cfg)
	runUI(cfg, eng)
}
