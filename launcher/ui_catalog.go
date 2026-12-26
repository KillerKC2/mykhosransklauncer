package main

import (
	"fmt"
	"os"
	"strconv"
	"strings"
)

func (u *UI) catalogSnapshot() (string, bool, bool, []modEntry) {
	u.catMu.Lock()
	defer u.catMu.Unlock()
	res := make([]modEntry, len(u.catResults))
	copy(res, u.catResults)
	return u.catStatus, u.catStatusErr, u.catBusy, res
}

func (u *UI) catalogHasData() bool {
	u.catMu.Lock()
	defer u.catMu.Unlock()
	return len(u.catResults) > 0 || u.catStatus != "" || u.catBusy
}

func (u *UI) setCatalogSource(src int) {
	u.catMu.Lock()
	if u.catSource != src {
		u.catSource = src
		u.catResults = nil
		u.catStatus = ""
		u.catStatusErr = false
		u.scroll = 0
		u.scrollTarget = 0
	}
	u.catMu.Unlock()
}

func (u *UI) resetCatalogScroll() {
	u.scroll = 0
	u.scrollTarget = 0
}

func (u *UI) clampScroll() {
	u.catMu.Lock()
	n := len(u.catResults)
	u.catMu.Unlock()
	l := u.layout()
	viewH := l.catList.bottom - l.catList.top
	var content int32
	if n > 0 {
		content = int32(n)*l.rowStep - (l.rowStep - l.rowH)
	}
	maxScroll := content - viewH
	if maxScroll < 0 {
		maxScroll = 0
	}
	if u.scrollTarget < 0 {
		u.scrollTarget = 0
	}
	if u.scrollTarget > float32(maxScroll) {
		u.scrollTarget = float32(maxScroll)
	}
}

func (u *UI) pasteCatalogQuery() {
	text := strings.TrimSpace(clipboardText())
	if text == "" {
		return
	}
	var out []rune
	for _, r := range text {
		if r == ' ' || (r >= 33 && r <= 126) || (r >= 0x0400 && r <= 0x04FF) {
			out = append(out, r)
		}
	}
	if len(out) > 300 {
		out = out[:300]
	}
	u.catSearch = out
}

func (u *UI) startCatalogTop() {
	u.catMu.Lock()
	if u.catBusy {
		u.catMu.Unlock()
		return
	}
	u.catBusy = true
	u.catStatus = "Загрузка популярных модов Modrinth..."
	u.catStatusErr = false
	u.catMu.Unlock()
	mc := u.cfg.MCVersion
	go func() {
		res, err := topModrinth(mc, 30)
		u.catMu.Lock()
		defer u.catMu.Unlock()
		u.catBusy = false
		u.resetCatalogScroll()
		if err != nil {
			u.catStatus = err.Error()
			u.catStatusErr = true
			u.catResults = nil
			return
		}
		u.catResults = res
		u.catStatusErr = false
		u.catStatus = "Популярные моды Modrinth (Fabric " + mc + "): " + strconv.Itoa(len(res))
	}()
}

func (u *UI) startCatalogSearch() {
	u.catMu.Lock()
	if u.catBusy {
		u.catMu.Unlock()
		return
	}
	query := strings.TrimSpace(string(u.catSearch))
	src := u.catSource
	if query == "" {
		u.catStatus = "Введите название мода для поиска"
		u.catStatusErr = true
		u.catMu.Unlock()
		return
	}
	lookup := query
	if hasCyrillic(query) {
		if t := strings.TrimSpace(translitRu(query)); t != "" {
			lookup = t
		}
	}
	u.catBusy = true
	u.catStatus = "Поиск в " + sourceName(src) + ": " + lookup + "..."
	u.catStatusErr = false
	u.catMu.Unlock()
	mc := u.cfg.MCVersion
	go func() {
		var res []modEntry
		var err error
		if src == sourceCurseForge {
			res, err = searchCurseForge(lookup, mc, 20)
			if (err != nil || len(res) == 0) && lookup != query {
				if r2, e2 := searchCurseForge(query, mc, 20); e2 == nil && len(r2) > 0 {
					res, err = r2, nil
				}
			}
		} else {
			res, err = searchModrinth(lookup, mc, 20)
			if err == nil && len(res) == 0 && lookup != query {
				res, err = searchModrinth(query, mc, 20)
			}
		}
		u.catMu.Lock()
		defer u.catMu.Unlock()
		u.catBusy = false
		u.resetCatalogScroll()
		if err != nil {
			u.catStatus = err.Error()
			u.catStatusErr = true
			u.catResults = nil
			return
		}
		u.catResults = res
		u.catStatusErr = false
		if len(res) == 0 {
			u.catStatus = "Ничего не найдено для Fabric " + mc
		} else {
			u.catStatus = "Найдено: " + strconv.Itoa(len(res))
		}
	}()
}

func (u *UI) startCatalogRef() {
	u.catMu.Lock()
	if u.catBusy {
		u.catMu.Unlock()
		return
	}
	raw := strings.TrimSpace(string(u.catSearch))
	src := u.catSource
	if raw == "" {
		u.catStatus = "Вставьте в поле ссылку (modrinth.com/mod/…, curseforge.com/…/mc-mods/…, .jar) или ID (sodium)"
		u.catStatusErr = true
		u.catMu.Unlock()
		return
	}
	u.catBusy = true
	u.catStatus = "Скачивание по ссылке/ID: " + raw + "..."
	u.catStatusErr = false
	u.catMu.Unlock()
	mc := u.cfg.MCVersion
	dir := u.cfg.modsDir()
	go func() {
		_ = os.MkdirAll(dir, 0o755)
		name, err := installFromRef(raw, mc, dir, src)
		u.catMu.Lock()
		defer u.catMu.Unlock()
		u.catBusy = false
		if err != nil {
			u.catStatus = "Ошибка: " + err.Error()
			u.catStatusErr = true
			return
		}
		u.catStatus = "Установлен: " + name + " → mods"
		u.catStatusErr = false
	}()
}

func (u *UI) catalogInstall(idx int) {
	u.catMu.Lock()
	if u.catBusy || idx < 0 || idx >= len(u.catResults) {
		u.catMu.Unlock()
		return
	}
	entry := u.catResults[idx]
	u.catBusy = true
	u.catStatus = "Скачивание: " + entry.Title + "..."
	u.catStatusErr = false
	u.catMu.Unlock()
	mc := u.cfg.MCVersion
	dir := u.cfg.modsDir()
	go func() {
		_ = os.MkdirAll(dir, 0o755)
		setDownloadProgress(func(done, total int64) {
			u.catMu.Lock()
			defer u.catMu.Unlock()
			if !u.catBusy {
				return
			}
			if total > 0 {
				u.catStatus = fmt.Sprintf("Скачивание: %s — %s / %s (%.0f%%)", entry.Title, fmtMB(done), fmtMB(total), 100*float64(done)/float64(total))
			} else {
				u.catStatus = fmt.Sprintf("Скачивание: %s — %s", entry.Title, fmtMB(done))
			}
		})
		defer setDownloadProgress(nil)
		name, err := installModEntry(entry, mc, dir)
		u.catMu.Lock()
		defer u.catMu.Unlock()
		u.catBusy = false
		if err != nil {
			u.catStatus = "Ошибка: " + err.Error()
			u.catStatusErr = true
			return
		}
		u.catStatus = "Установлен: " + name + " → mods"
		u.catStatusErr = false
	}()
}

func (u *UI) pasteRepo() {
	text := strings.TrimSpace(clipboardText())
	if text == "" {
		return
	}
	var out []rune
	for _, r := range text {
		if r > 32 && r <= 126 {
			out = append(out, r)
		}
	}
	if len(out) > 100 {
		out = out[:100]
	}
	u.repoBuf = out
}

func (u *UI) applyRepoAndCheck() {
	u.saveSettings()
	if strings.TrimSpace(u.cfg.Repo) == "" {
		u.updMu.Lock()
		u.updStatus = "Укажите GitHub-репозиторий владельца (ник/репо)"
		u.updErr = true
		u.updMu.Unlock()
		return
	}
	u.startUpdateCheck(false)
}
