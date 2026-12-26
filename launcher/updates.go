package main

import (
	"fmt"
	"strings"
	"time"
)

const bundledChangelog = `# Обновления Мухосранск клиента

## 2.2.2 — 23.12.2026
- Исправлен XRay: теперь работает и с Sodium, и в ванильном рендере (скрытие блоков + перестройка мира).
- Исправлен краш при включении косметики (крылья, шляпа, маска).
- Подсветка выбранной вкладки в меню плавно перетекает к новой вкладке.
- Добавлена вкладка «Обновления» в клиенте и лаунчере.
- Убраны тряска и глитч из анимации смены режима.

## 2.1.0 — 22.12.2026
- Скрытый чит-режим, консоль в меню, чит-модули, косметика, вкладки Настройки/Игры/ИИ/Ресурсы/Python, привязка клавиш и другое.
`

func (u *UI) updatesRepo() string {
	repo := normalizeRepo(string(u.repoBuf))
	if repo == "" {
		repo = normalizeRepo(u.cfg.Repo)
	}
	if repo == "" {
		repo = defaultRepo
	}
	return repo
}

func (u *UI) startUpdatesFetch(force bool) {
	u.chMu.Lock()
	if u.chBusy || (u.chLoaded && !force) {
		u.chMu.Unlock()
		return
	}
	repo := u.updatesRepo()
	if repo == "" {
		if strings.TrimSpace(u.chText) == "" {
			u.chText = bundledChangelog
		}
		u.chSrc = "встроенный список"
		u.chStatus = "Укажите GitHub-репозиторий в Настройках — сюда загрузится UPDATES.md"
		u.chErr = true
		u.chLoaded = true
		u.chMu.Unlock()
		return
	}
	u.chBusy = true
	u.chErr = false
	u.chStatus = "Загрузка обновлений с GitHub..."
	u.chMu.Unlock()
	go func() {
		text, err := fetchChangelog(repo)
		u.chMu.Lock()
		defer u.chMu.Unlock()
		u.chBusy = false
		u.chLoaded = true
		if err != nil || strings.TrimSpace(text) == "" {
			if strings.TrimSpace(u.chText) == "" {
				u.chText = bundledChangelog
			}
			u.chSrc = "встроенный список"
			u.chErr = true
			u.chStatus = "Не удалось загрузить с GitHub — показан встроенный список"
			return
		}
		u.chText = text
		u.chSrc = "GitHub · " + repo
		u.chErr = false
		u.chStatus = "Обновлено: " + time.Now().Format("02.01.2006 15:04")
	}()
}

func fetchChangelog(repo string) (string, error) {
	var lastErr error
	for _, br := range []string{"main", "master"} {
		data, err := httpGetBytes("https://raw.githubusercontent.com/" + repo + "/" + br + "/UPDATES.md")
		if err == nil && strings.TrimSpace(string(data)) != "" {
			return string(data), nil
		}
		if err != nil {
			lastErr = err
		}
	}
	data, err := httpGetBytes("https://api.github.com/repos/" + repo + "/releases/latest")
	if err == nil {
		var rel ghRelease
		if jsonUnmarshal(data, &rel) == nil && strings.TrimSpace(rel.Body) != "" {
			return rel.Body, nil
		}
	} else {
		lastErr = err
	}
	if lastErr == nil {
		lastErr = fmt.Errorf("пустой ответ")
	}
	return "", lastErr
}

func wrapChangelog(hdc uintptr, text string, font uintptr, maxW int32) []string {
	var lines []string
	for _, raw := range strings.Split(strings.ReplaceAll(text, "\r", ""), "\n") {
		raw = strings.TrimRight(raw, " ")
		if strings.TrimSpace(raw) == "" {
			lines = append(lines, "")
			continue
		}
		words := strings.Fields(raw)
		if len(words) == 0 {
			lines = append(lines, "")
			continue
		}
		cur := words[0]
		for _, w := range words[1:] {
			cand := cur + " " + w
			if maxW > 0 && textWidth(hdc, cand, font) > maxW && cur != "" {
				lines = append(lines, cur)
				cur = w
			} else {
				cur = cand
			}
		}
		lines = append(lines, cur)
	}
	return lines
}

func changelogLineH(ln string) int32 {
	if strings.HasPrefix(ln, "## ") || strings.HasPrefix(ln, "# ") {
		return 26
	}
	if ln == "" {
		return 8
	}
	return 20
}

func (u *UI) clampUpdatesScroll() {
	l := u.layout()
	panel := l.chPanel
	viewH := panel.bottom - panel.top - 36
	if viewH < 1 {
		viewH = 1
	}
	u.chMu.Lock()
	total := int32(0)
	for _, ln := range u.chLines {
		total += changelogLineH(ln)
	}
	u.chMu.Unlock()
	maxScroll := total - viewH
	if maxScroll < 0 {
		maxScroll = 0
	}
	if u.chScrollTarget < 0 {
		u.chScrollTarget = 0
	}
	if u.chScrollTarget > float32(maxScroll) {
		u.chScrollTarget = float32(maxScroll)
	}
}

func (u *UI) drawUpdates(hdc uintptr, w, h int32) {
	l := u.layout()
	content := l.content
	titleW := content.right - content.left - 220
	if titleW < 120 {
		titleW = 120
	}
	drawText(hdc, "ОБНОВЛЕНИЯ", content.left, content.top, titleW, 30, u.fontHero, colText, dtLeft|dtVCenter|dtSingleLine)
	u.drawButton(hdc, l.updRefresh, "ОБНОВИТЬ", "updRefresh", false)

	u.chMu.Lock()
	text := u.chText
	status := u.chStatus
	errFlag := u.chErr
	busy := u.chBusy
	src := u.chSrc
	scroll := u.chScroll
	u.chMu.Unlock()
	if text == "" {
		text = bundledChangelog
	}
	repo := u.updatesRepo()
	sub := "Установлена v" + launcherVersion
	if repo != "" {
		sub += " · репозиторий: " + repo
	} else {
		sub += " · репозиторий не задан (Настройки → GitHub)"
	}
	if src != "" {
		sub += " · " + src
	}
	drawText(hdc, sub, content.left, content.top+28, content.right-content.left, 20, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
	scol := colTextDim
	if errFlag {
		scol = colRed
	}
	if busy && status == "" {
		status = "Загрузка..."
	}
	if status != "" {
		drawText(hdc, status, content.left, content.top+48, content.right-content.left, 20, u.fontSub, scol, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
	}

	panel := l.chPanel
	roundCard(hdc, panel, 12, colBorder, colCard, colCard)
	pad := int32(18)
	innerW := panel.right - panel.left - pad*2
	if innerW < 40 {
		return
	}

	u.chMu.Lock()
	needWrap := u.chLinesText != text || u.chLinesW != innerW || len(u.chLines) == 0
	u.chMu.Unlock()
	if needWrap {
		lines := wrapChangelog(hdc, text, u.fontSub, innerW)
		u.chMu.Lock()
		u.chLines = lines
		u.chLinesText = text
		u.chLinesW = innerW
		u.chMu.Unlock()
	}
	u.chMu.Lock()
	lines := append([]string(nil), u.chLines...)
	u.chMu.Unlock()

	total := int32(0)
	for _, ln := range lines {
		total += changelogLineH(ln)
	}
	viewH := panel.bottom - panel.top - pad*2
	if viewH < 1 {
		viewH = 1
	}
	maxScroll := total - viewH
	if maxScroll < 0 {
		maxScroll = 0
	}
	if u.chScrollTarget > float32(maxScroll) {
		u.chScrollTarget = float32(maxScroll)
	}
	if u.chScrollTarget < 0 {
		u.chScrollTarget = 0
	}
	if scroll > float32(maxScroll) {
		scroll = float32(maxScroll)
	}

	sd, _, _ := pSaveDC.Call(hdc)
	pIntersectClipRect.Call(hdc, uintptr(panel.left+8), uintptr(panel.top+8), uintptr(panel.right-8), uintptr(panel.bottom-8))
	y := panel.top + pad - int32(scroll)
	for _, ln := range lines {
		lh := changelogLineH(ln)
		if ln != "" && y+lh >= panel.top-30 && y <= panel.bottom+30 {
			switch {
			case strings.HasPrefix(ln, "## "):
				drawText(hdc, strings.TrimSpace(ln[3:]), panel.left+pad, y, innerW, 24, u.fontTitle, colAccent, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis|dtNoPrefix)
			case strings.HasPrefix(ln, "# "):
				drawText(hdc, strings.TrimSpace(ln[2:]), panel.left+pad, y, innerW, 24, u.fontHero, colText, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis|dtNoPrefix)
			default:
				txt := ln
				if strings.HasPrefix(txt, "- ") || strings.HasPrefix(txt, "* ") {
					txt = "• " + strings.TrimSpace(txt[2:])
				}
				drawText(hdc, txt, panel.left+pad, y, innerW, 18, u.fontSub, colText, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis|dtNoPrefix)
			}
		}
		y += lh
	}
	pRestoreDC.Call(hdc, sd)

	if maxScroll > 0 {
		thumbH := viewH * viewH / total
		if thumbH < 30 {
			thumbH = 30
		}
		ty := panel.top + pad + int32(float32(viewH-thumbH)*(scroll/float32(maxScroll)))
		fillRound(hdc, panel.right-10, panel.top+pad, 5, viewH, 2, colTrack)
		fillRound(hdc, panel.right-10, ty, 5, thumbH, 2, colAccent)
	}
}
