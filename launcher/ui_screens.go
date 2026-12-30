package main

import (
	"fmt"
	"math"
	"strconv"
	"strings"
	"time"
)

func boolToF(b bool) float32 {
	if b {
		return 1
	}
	return 0
}

func clampI32(v, lo, hi int32) int32 {
	if v < lo {
		return lo
	}
	if v > hi {
		return hi
	}
	return v
}

func (u *UI) updAvailState() bool {
	u.updMu.Lock()
	defer u.updMu.Unlock()
	return u.updAvail
}

// licForever — активна бессрочная лицензия (ключ free).
func (u *UI) licForever() bool {
	return !u.licenseExp.IsZero() && u.licenseExp.Year() >= 9999
}

// ---------- Раскладка ----------

func (u *UI) layout() uiLayout {
	w, h := u.w, u.h
	if w <= 0 {
		w = clientW
	}
	if h <= 0 {
		h = clientH
	}
	l := uiLayout{w: w, h: h}
	l.header = rect{0, 0, w, headerH}
	l.sidebar = rect{0, headerH, sidebarW, h}
	cx := int32(sidebarW + padX)
	cy := int32(headerH + 18)
	cw := w - cx - padX
	ch := h - cy - padX
	l.content = rect{cx, cy, cx + cw, cy + ch}

	// пилюли в шапке
	const pillH = int32(38)
	const pillY = int32(28)
	verW := int32(96)
	licW := int32(272)
	if u.updAvailState() {
		ubW := int32(372)
		l.updateBtn = rect{w - padX - ubW, pillY, w - padX, pillY + pillH}
		l.licPill = rect{l.updateBtn.left - 12 - licW, pillY, l.updateBtn.left - 12, pillY + pillH}
	} else {
		l.verPill = rect{w - padX - verW, pillY, w - padX, pillY + pillH}
		l.licPill = rect{l.verPill.left - 12 - licW, pillY, l.verPill.left - 12, pillY + pillH}
	}

	switch u.screen {
	case scrMain:
		l.hero = rect{cx, cy, cx + cw, cy + 198}
		rowY := cy + 198 + 18
		l.play = rect{cx + cw - 300, rowY, cx + cw, rowY + 60}
		l.stopBtn = rect{cx + cw - 300, rowY + 64, cx + cw - 150, rowY + 86}
		l.playNoClient = rect{cx + cw - 142, rowY + 64, cx + cw, rowY + 86}
		l.nickField = rect{cx, rowY + 24, cx + 320, rowY + 70}
		l.ramZone = rect{cx + 352, rowY, cx + cw - 300 - 20, rowY + 72}
		l.ramSlider = rect{l.ramZone.left, rowY + 38, l.ramZone.right, rowY + 54}
		l.logPanel = rect{cx, rowY + 86 + 18, cx + cw, cy + ch}
	case scrSettings:
		gap := int32(20)
		colW := (cw - gap) / 2
		x0 := cx
		rx := cx + colW + gap
		l.profileCard = rect{x0, cy, x0 + colW, cy + 176}
		l.nickField = rect{x0 + 20, cy + 66, x0 + colW - 20, cy + 110}
		l.ramZone = rect{x0 + 20, cy + 122, x0 + colW - 20, cy + 166}
		l.ramSlider = rect{l.ramZone.left, cy + 140, l.ramZone.right, cy + 152}
		l.licenseCard = rect{x0, cy + 192, x0 + colW, cy + 192 + 250}
		l.unlink = rect{x0 + 20, cy + 192 + 168, x0 + 20 + 250, cy + 192 + 168 + 46}
		skinTop := cy + 192 + 250 + 16
		l.skinCard = rect{x0, skinTop, x0 + colW, skinTop + 150}
		l.skinPick = rect{x0 + 20, skinTop + 98, x0 + 20 + 178, skinTop + 98 + 38}
		l.skinClear = rect{l.skinPick.right + 8, skinTop + 98, l.skinPick.right + 8 + 104, skinTop + 98 + 38}
		l.skinFolder = rect{l.skinClear.right + 8, skinTop + 98, l.skinClear.right + 8 + 114, skinTop + 98 + 38}
		l.foldersCard = rect{rx, cy, rx + colW, cy + 132}
		l.gamedir = rect{rx + 20, cy + 52, rx + 20 + 200, cy + 52 + 44}
		l.modsdir = rect{rx + 20 + 212, cy + 52, rx + 20 + 212 + 200, cy + 52 + 44}
		l.githubCard = rect{rx, cy + 148, rx + colW, cy + 148 + 268}
		l.repoField = rect{rx + 20, cy + 148 + 64, rx + colW - 20, cy + 148 + 64 + 44}
		l.checkUpd = rect{rx + 20, cy + 148 + 120, rx + 20 + 244, cy + 148 + 120 + 44}
		l.applyUpd = rect{rx + 20 + 258, cy + 148 + 120, rx + 20 + 258 + 150, cy + 148 + 120 + 44}
	case scrMods:
		btnH := int32(46)
		l.catTop = rect{cx + cw - 86, cy, cx + cw, cy + btnH}
		l.catRef = rect{l.catTop.left - 10 - 128, cy, l.catTop.left - 10, cy + btnH}
		l.catFind = rect{l.catRef.left - 10 - 100, cy, l.catRef.left - 10, cy + btnH}
		l.catSearch = rect{cx, cy, l.catFind.left - 12, cy + btnH}
		row2 := cy + btnH + 14
		l.catSrcMod = rect{cx, row2, cx + 122, row2 + 34}
		l.catSrcCf = rect{cx + 132, row2, cx + 132 + 122, row2 + 34}
		l.catList = rect{cx, row2 + 48, cx + cw, cy + ch}
		l.rowH = 86
		l.rowStep = 98
	case scrUpdates:
		l.updRefresh = rect{cx + cw - 200, cy, cx + cw, cy + 44}
		l.chPanel = rect{cx, cy + 78, cx + cw, cy + ch - 18}
	}
	if u.screen == scrActivation {
		cardW := int32(680)
		if w-80 < cardW {
			cardW = w - 80
		}
		cardH := int32(452)
		x := (w - cardW) / 2
		y := headerH + (h-headerH-cardH)/2
		if y < headerH+14 {
			y = headerH + 14
		}
		l.actCard = rect{x, y, x + cardW, y + cardH}
		l.keyField = rect{x + 44, y + 206, x + cardW - 44, y + 206 + 48}
		l.actBtn = rect{x + 44, y + 276, x + 44 + 240, y + 276 + 48}
		l.pasteBtn = rect{x + 44 + 256, y + 276, x + 44 + 256 + 230, y + 276 + 48}
	}
	return l
}

// navItemY — верхняя координата i-го пункта бокового меню.
func navItemY(i int) int32 { return int32(headerH+26) + int32(i)*58 }

type navItem struct {
	id, label, glyph string
	screen           int
}

func (u *UI) navItems() []navItem {
	items := []navItem{
		{"navMain", "Главная", "⌂", scrMain},
		{"navMods", "Каталог модов", "▦", scrMods},
		{"navSettings", "Настройки", "⚙", scrSettings},
	}
	if u.isAdmin() {
		items = append(items, navItem{"navAdmin", "Админ-панель", "★", scrAdmin})
	}
	items = append(items, navItem{"navSupport", "Поддержка", "✉", scrSupport})
	return items
}

func (u *UI) telegramRect() rect {
	idx := 3
	if items := u.navItems(); u.licensed && u.screen != scrActivation {
		idx = len(items)
	}
	y := navItemY(idx) + 8
	return rect{12, y, sidebarW - 12, y + 42}
}

// ---------- Зоны кликов ----------

func (u *UI) buildZones() {
	l := u.layout()
	u.zones = u.zones[:0]
	u.zones = append(u.zones, zone{u.telegramRect(), "telegram"})
	if l.updateBtn.right > 0 && u.updAvailState() {
		u.zones = append(u.zones, zone{l.updateBtn, "updateBanner"})
	}
	if u.licensed && u.screen != scrActivation && l.licPill.right > 0 {
		u.zones = append(u.zones, zone{l.licPill, "licensePill"})
	}
	if u.licensed && u.screen != scrActivation {
		for i, it := range u.navItems() {
			y := navItemY(i)
			u.zones = append(u.zones, zone{rect{12, y, sidebarW - 12, y + 50}, it.id})
		}
	}
	switch u.screen {
	case scrActivation:
		u.zones = append(u.zones, zone{l.keyField, "keyfield"}, zone{l.actBtn, "activate"}, zone{l.pasteBtn, "paste"})
	case scrMain:
		u.zones = append(u.zones, zone{l.nickField, "nick"}, zone{l.ramZone, "ram"}, zone{l.play, "play"},
			zone{l.stopBtn, "stopGame"}, zone{l.playNoClient, "playNoClient"})
	case scrSettings:
		u.zones = append(u.zones, zone{l.nickField, "nick"}, zone{l.ramZone, "ram"}, zone{l.unlink, "unlink"},
			zone{l.gamedir, "gamedir"}, zone{l.modsdir, "modsdir"}, zone{l.repoField, "repoField"}, zone{l.checkUpd, "checkUpd"},
			zone{l.skinPick, "skinPick"}, zone{l.skinClear, "skinClear"}, zone{l.skinFolder, "skinFolder"})
		if u.updAvailState() {
			u.zones = append(u.zones, zone{l.applyUpd, "applyUpd"})
		}
	case scrMods:
		u.zones = append(u.zones, zone{l.catSearch, "catSearchField"}, zone{l.catFind, "catSearchBtn"},
			zone{l.catRef, "catRefBtn"}, zone{l.catTop, "catTopBtn"},
			zone{l.catSrcMod, "catSrcMod"}, zone{l.catSrcCf, "catSrcCf"})
		_, _, _, results := u.catalogSnapshot()
		for i := range results {
			y := l.catList.top - int32(u.scroll) + int32(i)*l.rowStep
			if y+l.rowH <= l.catList.top || y >= l.catList.bottom {
				continue
			}
			u.zones = append(u.zones, zone{rect{l.catList.left, y, l.catList.right - 14, y + l.rowH}, "mod:" + strconv.Itoa(i)})
		}
	case scrAdmin:
		u.buildAdminZones()
	case scrSupport:
		u.buildSupportZones()
	}
}

// ---------- Общая отрисовка ----------

func (u *UI) draw(hdc uintptr, w, h int32) {
	u.buildZones()
	// статичный фон берём готовым из кэша (быстрый BitBlt вместо тяжёлых свечений)
	if u.bgW == w && u.bgH == h && u.bgDC != 0 {
		pBitBlt.Call(hdc, 0, 0, uintptr(w), uintptr(h), u.bgDC, 0, 0, 0x00CC0020)
	} else {
		u.renderBackgroundCache(hdc, w, h)
	}
	u.drawHeader(hdc, w, h)
	if u.screen == scrActivation {
		u.drawActivation(hdc, w, h)
		return
	}
	u.drawSidebar(hdc, w, h)
	switch u.screen {
	case scrSettings:
		u.drawSettings(hdc, w, h)
	case scrMods:
		u.drawCatalog(hdc, w, h)
	case scrAdmin:
		u.drawAdmin(hdc, w, h)
	case scrSupport:
		u.drawSupport(hdc, w, h)
	default:
		u.drawMain(hdc, w, h)
	}
	// плавное появление контента при смене экрана
	if a := u.easeTrans(); a < 1 {
		l := u.layout()
		alphaRect(hdc, l.content.left-10, l.content.top-10, l.content.right-l.content.left+20,
			l.content.bottom-l.content.top+20, colMainBg, uint8((1-a)*200))
	}
}

// renderBackgroundCache рисует статичный фон один раз на размер окна:
// градиент и крупные свечения. В кадре используется только BitBlt кэша.
func (u *UI) renderBackgroundCache(hdc uintptr, w, h int32) {
	gradFill(hdc, 0, 0, w, h, colBgTop, colBgBottom, true)
	drawGlow(hdc, w/2, h/3, int32(float32(w)*0.34), colAccent, 44)
	drawGlow(hdc, w-int32(float32(w)*0.08), h-int32(float32(h)*0.04), int32(float32(w)*0.30), colBlue, 36)
	drawGlow(hdc, int32(float32(w)*0.05), h/2, int32(float32(h)*0.42), rgb(60, 110, 200), 24)
}

func (u *UI) drawHeader(hdc uintptr, w, h int32) {
	l := u.layout()
	gradFill(hdc, 0, 0, w, headerH, rgb(19, 21, 33), rgb(11, 13, 20), true)
	alphaRect(hdc, 0, headerH-1, w, 1, rgb(90, 100, 140), 130)
	gradFill(hdc, 0, 0, w, 3, colAccent, colAccent2, false)
	glowA := uint8(60 + 28*math.Sin(float64(u.timeSec)*2.0))
	drawGlow(hdc, 26+29, 18+29, 64, colAccent, glowA)
	drawLogo(hdc, 26, 18, 58)
	drawText(hdc, strings.ToUpper(appNameCyr), 102, 18, 560, 36, u.fontBrand, colText, dtLeft|dtVCenter|dtSingleLine)
	drawText(hdc, appNameEn+"  ·  Minecraft "+u.cfg.MCVersion+"  ·  Fabric", 102, 52, 560, 20, u.fontSub, colTextDim, dtLeft|dtVCenter|dtSingleLine)
	if u.licensed && u.screen != scrActivation && l.licPill.right > 0 {
		u.drawLicensePill(hdc, l.licPill)
	}
	if l.updateBtn.right > 0 {
		u.drawUpdateButton(hdc, l.updateBtn)
	} else if l.verPill.right > 0 {
		fillRound(hdc, l.verPill.left, l.verPill.top, l.verPill.right-l.verPill.left, l.verPill.bottom-l.verPill.top, 19, colTrack)
		drawText(hdc, "v"+launcherVersion, l.verPill.left, l.verPill.top, l.verPill.right-l.verPill.left, l.verPill.bottom-l.verPill.top, u.fontBtnSm, colAccent, dtCenter|dtVCenter|dtSingleLine)
	}
}

func (u *UI) drawLicensePill(hdc uintptr, r rect) {
	w, h := r.right-r.left, r.bottom-r.top
	if w < 60 {
		return
	}
	fillRound(hdc, r.left, r.top, w, h, 19, colTrack)
	active := u.licensed && !u.licenseExp.IsZero() && time.Now().Before(u.licenseExp)
	dotCol := colGreen
	if !active {
		dotCol = colRed
	}
	pulse := 0.65 + 0.35*math.Sin(float64(u.timeSec)*3.2)
	cy := (r.top + r.bottom) / 2
	drawGlow(hdc, r.left+22, cy, 14, dotCol, uint8(110*pulse))
	fillRound(hdc, r.left+17, cy-5, 10, 10, 5, dotCol)
	txt := "Лицензия не активна"
	if active {
		if u.licForever() {
			txt = "Лицензия навсегда"
		} else {
			txt = "Лицензия до " + u.licenseExp.Format("02.01.2006")
		}
	}
	drawText(hdc, txt, r.left+36, r.top, w-46, h, u.fontBtnSm, colTextDim, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
}

func (u *UI) drawUpdateButton(hdc uintptr, r rect) {
	u.updMu.Lock()
	updating, avail, ver, prog := u.updating, u.updAvail, u.updVersion, u.updProgress
	u.updMu.Unlock()
	if !avail {
		return
	}
	hv := u.anim("updbtn", boolToF(u.hover == "updateBanner"))
	w, h := r.right-r.left, r.bottom-r.top
	pulse := 0.5 + 0.5*math.Sin(float64(u.timeSec)*3.0)
	drawGlow(hdc, (r.left+r.right)/2, (r.top+r.bottom)/2, int32(float32(w)*0.52), colAccent2, uint8(55+55*pulse))
	fillRound(hdc, r.left, r.top, w, h, 19, colAccent2)
	fillRound(hdc, r.left+1, r.top+1, w-2, h-2, 18, mixColor(rgb(255, 150, 70), rgb(255, 205, 120), hv))
	label := "▲  ДОСТУПНО ОБНОВЛЕНИЕ v" + ver + "  ·  ОБНОВИТЬ"
	if updating {
		label = fmt.Sprintf("ОБНОВЛЕНИЕ… %d%%", int(prog*100))
	}
	drawText(hdc, label, r.left, r.top, w, h, u.fontLabel, colDark, dtCenter|dtVCenter|dtSingleLine)
}

func (u *UI) drawSidebar(hdc uintptr, w, h int32) {
	gradFill(hdc, 0, headerH, sidebarW, h-headerH, rgb(14, 16, 25), rgb(10, 11, 17), true)
	alphaRect(hdc, sidebarW-1, headerH, 1, h-headerH, rgb(90, 100, 140), 90)

	items := u.navItems()
	for i, it := range items {
		y := navItemY(i)
		r := rect{12, y, sidebarW - 12, y + 50}
		hv := u.anim("nav:"+it.id, boolToF(u.hover == it.id))
		act := u.anim("navact:"+it.id, boolToF(u.screen == it.screen))
		rw, rh := r.right-r.left, r.bottom-r.top
		if act > 0.01 {
			drawGlow(hdc, (r.left+r.right)/2, (r.top+r.bottom)/2, rw/2+16, colAccent, uint8(70*act))
			fillRound(hdc, r.left, r.top, rw, rh, 12, mixColor(colCard, colAccent, act*0.9))
		}
		if hv > 0.01 && act < 0.99 {
			fillRound(hdc, r.left, r.top, rw, rh, 12, mixColor(rgb(14, 16, 25), colCardHi, hv*(1-act)))
		}
		txtCol := mixColor(colTextDim, colText, hv*(1-act)+act)
		if act > 0.5 {
			txtCol = colText
		}
		drawText(hdc, it.glyph, r.left+16, r.top, 24, rh, u.fontTitle, txtCol, dtLeft|dtVCenter|dtSingleLine)
		drawText(hdc, it.label, r.left+44, r.top, rw-50, rh, u.fontTitle, txtCol, dtLeft|dtVCenter|dtSingleLine)
	}

	// кнопка обратной связи в Telegram
	{
		tg := u.telegramRect()
		hv := u.anim("nav:telegram", boolToF(u.hover == "telegram"))
		drawGlow(hdc, (tg.left+tg.right)/2, (tg.top+tg.bottom)/2, (tg.right-tg.left)/2+12, rgb(42, 171, 238), uint8(26+46*hv))
		fillRound(hdc, tg.left, tg.top, tg.right-tg.left, tg.bottom-tg.top, 12, mixColor(rgb(24, 40, 62), rgb(42, 171, 238), 0.25+0.55*hv))
		drawText(hdc, "✈", tg.left+16, tg.top, 24, tg.bottom-tg.top, u.fontTitle, colText, dtLeft|dtVCenter|dtSingleLine)
		drawText(hdc, "Telegram · связь", tg.left+44, tg.top, tg.right-tg.left-50, tg.bottom-tg.top, u.fontBtnSm, colText, dtLeft|dtVCenter|dtSingleLine)
	}

	// нижняя карточка лицензии
	by := h - 96
	fillRound(hdc, 12, by, sidebarW-24, 74, 12, rgb(16, 18, 28))
	active := u.licensed && !u.licenseExp.IsZero() && time.Now().Before(u.licenseExp)
	dotCol := colGreen
	stTxt := "Лицензия активна"
	if !active {
		dotCol = colRed
		stTxt = "Лицензия не активна"
	}
	fillRound(hdc, 24, by+17, 8, 8, 4, dotCol)
	drawText(hdc, stTxt, 38, by+10, sidebarW-60, 22, u.fontBtnSm, colText, dtLeft|dtVCenter|dtSingleLine)
	exp := "—"
	if u.licForever() {
		exp = "навсегда"
	} else if !u.licenseExp.IsZero() {
		exp = "до " + u.licenseExp.Format("02.01.2006")
	}
	drawText(hdc, exp+"  ·  ID "+u.licenseID, 24, by+34, sidebarW-48, 18, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine)
	drawText(hdc, appNameEn+" v"+launcherVersion, 24, h-22, sidebarW-48, 18, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
}

// ---------- Кнопки и поля ----------

func (u *UI) drawButton(hdc uintptr, r rect, label, id string, primary bool) {
	hv := u.anim("btn:"+id, boolToF(u.hover == id))
	w, h := r.right-r.left, r.bottom-r.top
	if w <= 0 || h <= 0 {
		return
	}
	if primary {
		drawGlow(hdc, (r.left+r.right)/2, (r.top+r.bottom)/2, int32(float32(w)*0.62), colAccent, uint8(42+55*hv))
		fillRound(hdc, r.left, r.top, w, h, 12, mixColor(colAccent, colAccentHi, hv))
		fillRound(hdc, r.left+1, r.top+1, w-2, h-2, 11, mixColor(mixColor(colAccent, colAccentHi, 0.55*hv), colAccent2, 0.25+0.15*hv))
		drawText(hdc, label, r.left, r.top, w, h, u.fontBtnSm, colDark, dtCenter|dtVCenter|dtSingleLine)
	} else {
		fillRound(hdc, r.left, r.top, w, h, 12, mixColor(colBorder, colBorderHi, hv))
		fillRound(hdc, r.left+1, r.top+1, w-2, h-2, 11, mixColor(colCard, colCardHi, hv))
		alphaRect(hdc, r.left+3, r.top+2, w-6, 1, rgb(255, 255, 255), uint8(22+22*hv))
		drawText(hdc, label, r.left, r.top, w, h, u.fontBtnSm, mixColor(colTextDim, colText, 0.5+0.5*hv), dtCenter|dtVCenter|dtSingleLine)
	}
}

func (u *UI) drawInput(hdc uintptr, r rect, text, placeholder string, focused bool, font, fontPh uintptr, id string) {
	hv := u.anim("inp:"+id, boolToF(focused || u.hover == id))
	w, h := r.right-r.left, r.bottom-r.top
	if focused {
		pulse := 0.65 + 0.35*math.Sin(float64(u.timeSec)*3.4)
		fillRound(hdc, r.left-1, r.top-1, w+2, h+2, 11, mixColor(colAccent, colAccentHi, float32(pulse*0.7)))
	} else {
		fillRound(hdc, r.left-1, r.top-1, w+2, h+2, 11, mixColor(colBorder, colBorderHi, hv))
	}
	fillRound(hdc, r.left, r.top, w, h, 10, colLogBg)
	innerW := w - 28
	if text == "" {
		drawText(hdc, placeholder, r.left+14, r.top, innerW, h, fontPh, colTextMut, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
		return
	}
	shown := text
	for textWidth(hdc, shown, font) > innerW-10 && len(shown) > 3 {
		shown = shown[1:]
	}
	drawText(hdc, shown, r.left+14, r.top, innerW, h, font, colText, dtLeft|dtVCenter|dtSingleLine)
	if focused && math.Mod(u.timeSec, 1.0) < 0.55 {
		tw := textWidth(hdc, shown, font)
		if r.left+14+tw+8 < r.right-10 {
			fillRect(hdc, r.left+14+tw+4, r.top+12, 2, h-24, colAccent)
		}
	}
}

func (u *UI) drawRAM(hdc uintptr, l uiLayout, yLabel, xLabel, labelW int32) {
	drawText(hdc, "ПАМЯТЬ", xLabel, yLabel, 120, 18, u.fontLabel, colTextMut, dtLeft|dtVCenter|dtSingleLine)
	drawText(hdc, fmt.Sprintf("%d МБ", u.ramMB), xLabel, yLabel, labelW, 18, u.fontLabel, colAccent, dtRight|dtVCenter|dtSingleLine)
	tr := l.ramSlider
	trackH := int32(8)
	ty := (tr.top + tr.bottom - trackH) / 2
	tw := tr.right - tr.left
	if tw <= 0 {
		return
	}
	fillRound(hdc, tr.left, ty, tw, trackH, 4, colTrack)
	frac := float32(u.ramMB-minRAM) / float32(maxRAM-minRAM)
	fw := int32(float32(tw) * frac)
	if fw < 8 {
		fw = 8
	}
	gradFill(hdc, tr.left, ty, fw, trackH, colAccent, colAccent2, false)
	kx := tr.left + fw
	ky := (tr.top + tr.bottom) / 2
	drawGlow(hdc, kx, ky, 18, colAccent, 90)
	fillRound(hdc, kx-8, ky-8, 16, 16, 8, colText)
	fillRound(hdc, kx-4, ky-4, 8, 8, 4, colAccent)
}

// ---------- Экран активации ----------

func (u *UI) drawActivation(hdc uintptr, w, h int32) {
	l := u.layout()
	c := l.actCard
	cw := c.right - c.left
	drawGlow(hdc, (c.left+c.right)/2, (c.top+c.bottom)/2, int32(float32(cw)*0.75), colAccent, 66)
	roundCard(hdc, c, 20, colBorderHi, rgb(24, 26, 40), rgb(14, 16, 25))
	lg := int32(104)
	drawGlow(hdc, (c.left+c.right)/2, c.top+30+lg/2, 98, colAccent, uint8(65+30*math.Sin(float64(u.timeSec)*2.2)))
	drawLogo(hdc, (c.left+c.right)/2-lg/2, c.top+30, lg)
	drawText(hdc, "АКТИВАЦИЯ ПО КЛЮЧУ", c.left+44, c.top+146, cw-88, 26, u.fontTitle, colAccent, dtCenter|dtVCenter|dtSingleLine)
	drawText(hdc, "Введите ключ, который выдал владелец клиента. Ключ имеет срок действия.", c.left+44, c.top+174, cw-88, 20, u.fontSub, colTextDim, dtCenter|dtVCenter|dtSingleLine)

	kf := l.keyField
	pulse := 0.5 + 0.5*math.Sin(float64(u.timeSec)*3.0)
	fillRound(hdc, kf.left-1, kf.top-1, kf.right-kf.left+2, kf.bottom-kf.top+2, 12, mixColor(colBorderHi, colAccentHi, float32(pulse)))
	fillRound(hdc, kf.left, kf.top, kf.right-kf.left, kf.bottom-kf.top, 11, colLogBg)
	keyText := string(u.keyInput)
	innerW := kf.right - kf.left - 28
	if keyText == "" {
		drawText(hdc, "MUKH-XXXX-XXXX-XXXX-XXXX   (вставьте Ctrl+V)", kf.left+14, kf.top, innerW, kf.bottom-kf.top, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
	} else {
		shown := keyText
		for textWidth(hdc, shown, u.fontValue) > innerW-14 && len(shown) > 6 {
			shown = shown[1:]
		}
		drawText(hdc, shown, kf.left+14, kf.top, innerW, kf.bottom-kf.top, u.fontValue, colText, dtLeft|dtVCenter|dtSingleLine)
		if math.Mod(u.timeSec, 1.0) < 0.55 {
			tw := textWidth(hdc, shown, u.fontValue)
			if tw+24 < innerW {
				fillRect(hdc, kf.left+14+tw+3, kf.top+11, 2, kf.bottom-kf.top-22, colAccent)
			}
		}
	}

	u.drawButton(hdc, l.actBtn, "АКТИВИРОВАТЬ", "activate", true)
	u.drawButton(hdc, l.pasteBtn, "ВСТАВИТЬ (Ctrl+V)", "paste", false)

	if u.keyMsg != "" {
		msgCol := colGreen
		if u.keyMsgErr {
			msgCol = colRed
		}
		drawText(hdc, u.keyMsg, c.left+44, l.actBtn.bottom+14, cw-88, 40, u.fontSub, msgCol, dtLeft|dtVCenter|dtWordBreak|dtNoPrefix)
	}
	drawText(hdc, "Ключ проверяется через сайт ключей и сохраняется в %APPDATA%\\MukhosranskClient\\license.dat", c.left+44, c.bottom-54, cw-88, 18, u.fontSub, colTextMut, dtCenter|dtVCenter|dtSingleLine|dtEndEllipsis|dtNoPrefix)
	drawText(hdc, appNameEn+" v"+launcherVersion, c.left+44, c.bottom-30, cw-88, 18, u.fontSub, colTextMut, dtCenter|dtVCenter|dtSingleLine)
}

// ---------- Главный экран ----------

func (u *UI) drawMain(hdc uintptr, w, h int32) {
	l := u.layout()
	hr := l.hero
	roundCard(hdc, hr, 18, colBorder, rgb(24, 27, 42), rgb(15, 17, 27))
	lg := int32(132)
	lx := hr.left + 28
	ly := hr.top + (hr.bottom-hr.top-lg)/2
	drawGlow(hdc, lx+lg/2, ly+lg/2, 112, colAccent, uint8(66+30*math.Sin(float64(u.timeSec)*2.0)))
	drawLogo(hdc, lx, ly, lg)
	tx := lx + lg + 26
	drawText(hdc, appNameCyr, tx, hr.top+22, hr.right-tx-20, 36, u.fontHero, colText, dtLeft|dtVCenter|dtSingleLine)
	drawText(hdc, "Minecraft "+u.cfg.MCVersion+" · Fabric · визуальный клиент", tx, hr.top+56, hr.right-tx-20, 20, u.fontSub, colTextDim, dtLeft|dtVCenter|dtSingleLine)
	badges := []string{"23 модуля", "F3 Spoofer", "Hitboxes", "Fullbright", "HUD-редактор", "Кастомные модули"}
	bx := tx
	for _, b := range badges {
		bw := textWidth(hdc, b, u.fontLabel) + 22
		if bx+bw > hr.right-20 {
			break
		}
		fillRound(hdc, bx, hr.top+88, bw, 26, 13, colTrack)
		drawText(hdc, b, bx, hr.top+88, bw, 26, u.fontLabel, colAccent, dtCenter|dtVCenter|dtSingleLine)
		bx += bw + 8
	}
	drawText(hdc, "mukhosransk-"+launcherVersion+".jar  ·  Fabric API  ·  правый Shift в игре — меню клиента", tx, hr.top+126, hr.right-tx-20, 18, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)

	// ник и память
	drawText(hdc, "НИКНЕЙМ", l.nickField.left, l.nickField.top-22, 200, 18, u.fontLabel, colTextMut, dtLeft|dtVCenter|dtSingleLine)
	u.drawInput(hdc, l.nickField, string(u.nick), "Введи никнейм", u.focus == "nick", u.fontValue, u.fontSub, "nick")
	u.drawRAM(hdc, l, l.ramZone.top, l.ramZone.left, l.ramZone.right-l.ramZone.left)

	running, stage, fraction, logs := u.eng.status()
	u.drawPlayButton(hdc, l.play, running)
	{
		hov := u.hover == "stopGame"
		sb := l.stopBtn
		drawGlow(hdc, (sb.left+sb.right)/2, (sb.top+sb.bottom)/2, 55, rgb(255, 90, 110), uint8(24+40*boolToF(hov)))
		fillRound(hdc, sb.left, sb.top, sb.right-sb.left, sb.bottom-sb.top, 9, mixColor(rgb(58, 24, 32), rgb(196, 56, 72), boolToF(hov)))
		drawText(hdc, "■  СТОП", sb.left, sb.top, sb.right-sb.left, sb.bottom-sb.top, u.fontBtnSm, colText, dtCenter|dtVCenter|dtSingleLine)
	}
	{
		hov := u.hover == "playNoClient"
		vb := l.playNoClient
		drawGlow(hdc, (vb.left+vb.right)/2, (vb.top+vb.bottom)/2, 55, rgb(80, 150, 230), uint8(20+38*boolToF(hov)))
		fillRound(hdc, vb.left, vb.top, vb.right-vb.left, vb.bottom-vb.top, 9, mixColor(rgb(24, 42, 66), rgb(42, 112, 190), boolToF(hov)))
		drawText(hdc, "БЕЗ КЛИЕНТА", vb.left, vb.top, vb.right-vb.left, vb.bottom-vb.top, u.fontBtnSm, colText, dtCenter|dtVCenter|dtSingleLine)
	}

	lp := l.logPanel
	if lp.bottom-lp.top > 80 {
		roundCard(hdc, lp, 14, colBorder, colPanel, colPanel)
		drawText(hdc, "ЗАПУСК ИГРЫ", lp.left+18, lp.top+10, 200, 18, u.fontLabel, colAccent, dtLeft|dtVCenter|dtSingleLine)
		st := stage
		if st == "" {
			st = "Готово к запуску"
		}
		drawText(hdc, trimToWidth(hdc, st, u.fontSub, lp.right-lp.left-36), lp.left+18, lp.top+28, lp.right-lp.left-36, 20, u.fontSub, colTextDim, dtLeft|dtVCenter|dtSingleLine)
		by := lp.top + 54
		bw := lp.right - lp.left - 36
		fillRound(hdc, lp.left+18, by, bw, 8, 4, colTrack)
		fw := int32(float32(bw) * float32(fraction))
		if fw > 0 {
			if fw < 8 {
				fw = 8
			}
			gradFill(hdc, lp.left+18, by, fw, 8, colAccent, colAccent2, false)
			shx := lp.left + 18 + int32(math.Mod(u.timeSec*180, float64(bw)))
			if shx < lp.left+18+fw-26 && shx > lp.left+18 {
				alphaRect(hdc, shx, by, 24, 8, rgb(255, 255, 255), 90)
			}
		}
		logTop := lp.top + 72
		lineH := int32(17)
		maxLines := int((lp.bottom - logTop - 8) / lineH)
		if maxLines > 0 {
			if len(logs) == 0 {
				drawText(hdc, "«ИГРАТЬ» — запуск с визуальным клиентом (при выходе обновления обновится обязательно). «БЕЗ КЛИЕНТА» — ванильный Minecraft.", lp.left+18, logTop, lp.right-lp.left-36, 20, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
			} else {
				start := len(logs) - maxLines
				if start < 0 {
					start = 0
				}
				for i, line := range logs[start:] {
					yy := logTop + int32(i)*lineH
					drawText(hdc, trimToWidth(hdc, line, u.fontLog, lp.right-lp.left-36), lp.left+18, yy, lp.right-lp.left-36, lineH, u.fontLog, colLogLine, dtLeft|dtVCenter|dtSingleLine)
				}
			}
		}
	}
}

func (u *UI) drawPlayButton(hdc uintptr, r rect, running bool) {
	hv := u.anim("btn:play", boolToF(u.hover == "play"))
	w, h := r.right-r.left, r.bottom-r.top
	if w <= 0 || h <= 0 {
		return
	}
	cx, cy := (r.left+r.right)/2, (r.top+r.bottom)/2
	if !running {
		pulse := float32(0.5 + 0.5*math.Sin(float64(u.timeSec)*2.4))
		drawGlow(hdc, cx, cy, int32(float32(w)*0.62), colAccent, uint8(40+42*pulse+38*hv))
		fillRound(hdc, r.left, r.top, w, h, 16, mixColor(colAccent, colAccentHi, 0.35+0.65*hv))
		fillRound(hdc, r.left+2, r.top+2, w-4, h-4, 14, mixColor(mixColor(colAccent, colAccentHi, 0.22+0.5*hv), colAccent2, 0.32+0.2*hv))
		// бегущий блик
		shx := r.left - 80 + int32(math.Mod(u.timeSec*220, float64(w+160)))
		alphaRect(hdc, clampI32(shx, r.left+8, r.right-30), r.top+8, 22, h-16, rgb(255, 255, 255), 44)
		drawText(hdc, "▶   ИГРАТЬ", r.left, r.top, w, h, u.fontBtn, colDark, dtCenter|dtVCenter|dtSingleLine)
	} else {
		fillRound(hdc, r.left, r.top, w, h, 16, colBorder)
		fillRound(hdc, r.left+1, r.top+1, w-2, h-2, 15, colPanelHi)
		drawText(hdc, "●  ИГРА ЗАПУЩЕНА", r.left, r.top, w, h, u.fontBtnSm, colGreen, dtCenter|dtVCenter|dtSingleLine)
	}
}

// ---------- Настройки ----------

func (u *UI) drawSettings(hdc uintptr, w, h int32) {
	l := u.layout()

	pc := l.profileCard
	roundCard(hdc, pc, 16, colBorder, colPanel, rgb(16, 18, 28))
	drawText(hdc, "ПРОФИЛЬ", pc.left+20, pc.top+12, 220, 18, u.fontLabel, colAccent, dtLeft|dtVCenter|dtSingleLine)
	drawText(hdc, "НИКНЕЙМ", l.nickField.left, l.nickField.top-22, 200, 18, u.fontLabel, colTextMut, dtLeft|dtVCenter|dtSingleLine)
	u.drawInput(hdc, l.nickField, string(u.nick), "Введи никнейм", u.focus == "nick", u.fontValue, u.fontSub, "nick")
	u.drawRAM(hdc, l, l.ramZone.top, l.ramZone.left, l.ramZone.right-l.ramZone.left)

	lc := l.licenseCard
	roundCard(hdc, lc, 16, colBorder, colPanel, rgb(16, 18, 28))
	drawText(hdc, "ЛИЦЕНЗИЯ", lc.left+20, lc.top+12, 220, 18, u.fontLabel, colAccent, dtLeft|dtVCenter|dtSingleLine)
	active := u.licensed && !u.licenseExp.IsZero() && time.Now().Before(u.licenseExp)
	stTxt, stCol := "Активна", colGreen
	if !active {
		stTxt, stCol = "Не активна / срок истёк", colRed
	}
	drawText(hdc, stTxt, lc.right-20-280, lc.top+12, 280, 18, u.fontLabel, stCol, dtRight|dtVCenter|dtSingleLine)
	expLine := "Срок действия: —"
	if u.licForever() {
		expLine = "Срок действия: навсегда (бесплатный ключ)"
	} else if !u.licenseExp.IsZero() {
		expLine = "Действует до: " + u.licenseExp.Format("02.01.2006")
	}
	drawText(hdc, expLine+"   ·   Класс: "+roleDisplayName(u.licenseRole)+"   ·   ID: "+u.licenseID, lc.left+20, lc.top+42, lc.right-lc.left-40, 20, u.fontSub, colTextDim, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
	drawText(hdc, trimToWidth(hdc, "Файл: "+licensePath(), u.fontSub, lc.right-lc.left-40), lc.left+20, lc.top+66, lc.right-lc.left-40, 20, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine)
	drawText(hdc, "Отвязка удаляет license.dat — затем можно ввести другой ключ.", lc.left+20, lc.top+92, lc.right-lc.left-40, 20, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)

	ur := l.unlink
	uhv := u.anim("btn:unlink", boolToF(u.hover == "unlink"))
	fillRound(hdc, ur.left-1, ur.top-1, ur.right-ur.left+2, ur.bottom-ur.top+2, 13, mixColor(colBorder, rgb(150, 60, 60), uhv))
	fillRound(hdc, ur.left, ur.top, ur.right-ur.left, ur.bottom-ur.top, 12, mixColor(colCard, rgb(176, 58, 58), uhv))
	drawText(hdc, "ОТВЯЗАТЬ КЛЮЧ", ur.left, ur.top, ur.right-ur.left, ur.bottom-ur.top, u.fontBtnSm, colText, dtCenter|dtVCenter|dtSingleLine)
	if u.licMsg != "" {
		drawText(hdc, trimToWidth(hdc, u.licMsg, u.fontSub, lc.right-lc.left-40), lc.left+20, ur.bottom+8, lc.right-lc.left-40, 22, u.fontSub, colRed, dtLeft|dtVCenter|dtSingleLine)
	}

	fc := l.foldersCard
	roundCard(hdc, fc, 16, colBorder, colPanel, rgb(16, 18, 28))
	drawText(hdc, "ПАПКИ", fc.left+20, fc.top+12, 220, 18, u.fontLabel, colAccent, dtLeft|dtVCenter|dtSingleLine)
	u.drawButton(hdc, l.gamedir, "Папка игры", "gamedir", false)
	u.drawButton(hdc, l.modsdir, "Папка mods", "modsdir", false)
	drawText(hdc, trimToWidth(hdc, u.cfg.GameDir, u.fontSub, fc.right-fc.left-40), fc.left+20, fc.bottom-32, fc.right-fc.left-40, 20, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine)

	gc := l.githubCard
	roundCard(hdc, gc, 16, colBorder, colPanel, rgb(16, 18, 28))
	drawText(hdc, "GITHUB · ОБНОВЛЕНИЯ", gc.left+20, gc.top+12, 300, 18, u.fontLabel, colAccent, dtLeft|dtVCenter|dtSingleLine)
	drawText(hdc, "Встроенный источник: "+defaultRepo, gc.left+20, gc.top+38, gc.right-gc.left-40, 18, u.fontSub, colTextDim, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
	u.drawInput(hdc, l.repoField, string(u.repoBuf), "репозиторий (ник/репо)", u.focus == "repo", u.fontValue, u.fontSub, "repo")
	u.drawButton(hdc, l.checkUpd, "ПРОВЕРИТЬ ОБНОВЛЕНИЯ", "checkUpd", false)
	if u.updAvailState() {
		u.drawButton(hdc, l.applyUpd, "ОБНОВИТЬ", "applyUpd", true)
	}
	u.updMu.Lock()
	st, stErr, chk, updOn, prog, ver := u.updStatus, u.updErr, u.updChecking, u.updating, u.updProgress, u.updVersion
	u.updMu.Unlock()
	scol := colTextDim
	if stErr {
		scol = colRed
	} else if updOn && ver != "" {
		scol = colGreen
	}
	y := l.checkUpd.bottom + 14
	if chk {
		st = "Проверка обновлений..."
	}
	if updOn {
		st = fmt.Sprintf("Скачивание обновления v%s… %d%%", ver, int(prog*100))
	}
	if st != "" {
		drawText(hdc, st, gc.left+20, y, gc.right-gc.left-40, 36, u.fontSub, scol, dtLeft|dtVCenter|dtWordBreak|dtNoPrefix)
	}
	if updOn {
		pbw := gc.right - gc.left - 40
		fillRound(hdc, gc.left+20, y+40, pbw, 8, 4, colTrack)
		fillRound(hdc, gc.left+20, y+40, int32(float32(pbw)*prog), 8, 4, colAccent)
	}
	drawText(hdc, "Игра с визуальным клиентом требует обновления; без клиента — кнопка «БЕЗ КЛИЕНТА».", gc.left+20, gc.bottom-26, gc.right-gc.left-40, 18, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)

	sc := l.skinCard
	if sc.bottom > 0 && sc.bottom <= l.content.bottom+8 {
		roundCard(hdc, sc, 16, colBorder, colPanel, rgb(16, 18, 28))
		drawText(hdc, "СКИН ИГРОКА", sc.left+20, sc.top+10, 240, 18, u.fontLabel, colAccent, dtLeft|dtVCenter|dtSingleLine)
		nick := strings.TrimSpace(string(u.nick))
		if nick == "" {
			nick = u.cfg.Nickname
		}
		status := "Скин не выбран — ванильный вид"
		scol := colTextDim
		if launcherSkinExists() {
			status = "Скин выбран: launcher.png"
			scol = colGreen
		}
		drawText(hdc, trimToWidth(hdc, status, u.fontSub, sc.right-sc.left-40), sc.left+20, sc.top+34, sc.right-sc.left-40, 20, u.fontSub, scol, dtLeft|dtVCenter|dtSingleLine)
		drawText(hdc, trimToWidth(hdc, "Ник: "+nick+"  ·  PNG 64×64 виден игрокам с лаунчером", u.fontSub, sc.right-sc.left-40), sc.left+20, sc.top+56, sc.right-sc.left-40, 18, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
		u.skinMu.Lock()
		msg, msgErr, busy := u.skinMsg, u.skinMsgErr, u.skinBusy
		u.skinMu.Unlock()
		if msg != "" {
			mcol := colTextDim
			if msgErr {
				mcol = colRed
			}
			drawText(hdc, trimToWidth(hdc, msg, u.fontSub, sc.right-sc.left-40), sc.left+20, sc.top+76, sc.right-sc.left-40, 18, u.fontSub, mcol, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
		}
		if busy {
			u.drawButton(hdc, l.skinPick, "ЗАГРУЗКА...", "skinPick", false)
		} else {
			u.drawButton(hdc, l.skinPick, "ВЫБРАТЬ СКИН", "skinPick", true)
		}
		u.drawButton(hdc, l.skinClear, "СБРОСИТЬ", "skinClear", false)
		u.drawButton(hdc, l.skinFolder, "ПАПКА", "skinFolder", false)
	}
}

// ---------- Каталог модов ----------

func (u *UI) drawPill(hdc uintptr, r rect, label string, active bool, id string) {
	hv := u.anim("pill:"+id, boolToF(u.hover == id))
	w, h := r.right-r.left, r.bottom-r.top
	if active {
		drawGlow(hdc, (r.left+r.right)/2, (r.top+r.bottom)/2, int32(float32(w)*0.6), colAccent, 60)
		fillRound(hdc, r.left, r.top, w, h, 17, mixColor(colAccent, colAccentHi, hv))
		drawText(hdc, label, r.left, r.top, w, h, u.fontBtnSm, colDark, dtCenter|dtVCenter|dtSingleLine)
	} else {
		fillRound(hdc, r.left, r.top, w, h, 17, mixColor(colTrack, colCardHi, hv))
		drawText(hdc, label, r.left, r.top, w, h, u.fontBtnSm, mixColor(colTextDim, colText, hv), dtCenter|dtVCenter|dtSingleLine)
	}
}

func fmtDownloads(n int64) string {
	switch {
	case n >= 1_000_000_000:
		return fmt.Sprintf("%.1f млрд", float64(n)/1e9)
	case n >= 1_000_000:
		return fmt.Sprintf("%.1f млн", float64(n)/1e6)
	case n >= 1_000:
		return fmt.Sprintf("%.1f тыс", float64(n)/1e3)
	default:
		return strconv.FormatInt(n, 10)
	}
}

func (u *UI) drawModCard(hdc uintptr, list rect, y int32, e modEntry, id string, busy bool) {
	r := rect{list.left, y, list.right - 14, y + 86}
	hv := u.anim("row:"+id, boolToF(u.hover == id))
	lift := int32(hv * 3)
	r.top -= lift
	r.bottom -= lift
	if hv > 0.02 {
		gr := int32(float32(r.right-r.left) * 0.35)
		if gr > 200 {
			gr = 200
		}
		drawGlow(hdc, (r.left+r.right)/2, (r.top+r.bottom)/2, gr, colAccent, uint8(28*hv))
	}
	roundCard(hdc, r, 14, mixColor(colBorder, colAccent, hv*0.8), mixColor(colCard, colCardHi, hv), mixColor(colCard, colCardHi, hv))
	fillRound(hdc, r.left+1, r.top+14, 4, 58, 2, mixColor(colAccent, colAccent2, hv))

	textW := r.right - 200 - (r.left + 22)
	title := e.Title
	if title == "" {
		title = e.ID
	}
	drawText(hdc, trimToWidth(hdc, title, u.fontTitle, textW), r.left+22, r.top+8, textW, 22, u.fontTitle, colText, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
	sub := e.Author
	if e.VersionInfo != "" {
		if sub != "" {
			sub += "  ·  "
		}
		sub += e.VersionInfo
	}
	drawText(hdc, trimToWidth(hdc, sub, u.fontSub, textW), r.left+22, r.top+30, textW, 16, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
	drawText(hdc, trimToWidth(hdc, e.Description, u.fontSub, textW), r.left+22, r.top+49, textW, 20, u.fontSub, colTextDim, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis|dtNoPrefix)

	if e.Downloads > 0 {
		drawText(hdc, fmtDownloads(e.Downloads)+" загрузок", r.right-14-170, r.top+10, 170, 18, u.fontSub, colTextMut, dtRight|dtVCenter|dtSingleLine)
	}
	aw := int32(104)
	ax := r.right - 14 - aw
	ay := r.top + 40
	if busy {
		fillRound(hdc, ax, ay, aw, 30, 15, colTrack)
		drawText(hdc, "…", ax, ay, aw, 30, u.fontBtnSm, colTextDim, dtCenter|dtVCenter|dtSingleLine)
	} else {
		fillRound(hdc, ax, ay, aw, 30, 15, mixColor(colAccent, colAccentHi, hv))
		drawText(hdc, "СКАЧАТЬ", ax, ay, aw, 30, u.fontLabel, colDark, dtCenter|dtVCenter|dtSingleLine)
	}
}

func (u *UI) drawCatalog(hdc uintptr, w, h int32) {
	l := u.layout()
	u.drawInput(hdc, l.catSearch, string(u.catSearch), "Название мода, ссылка или ID…", u.focus == "cat", u.fontValue, u.fontSub, "catSearchField")
	u.drawButton(hdc, l.catFind, "НАЙТИ", "catSearchBtn", true)
	u.drawButton(hdc, l.catRef, "ССЫЛКА / ID", "catRefBtn", false)
	u.drawButton(hdc, l.catTop, "▲ ТОП", "catTopBtn", false)

	u.catMu.Lock()
	src := u.catSource
	u.catMu.Unlock()
	u.drawPill(hdc, l.catSrcMod, "Modrinth", src == sourceModrinth, "catSrcMod")
	u.drawPill(hdc, l.catSrcCf, "CurseForge", src == sourceCurseForge, "catSrcCf")

	status, statusErr, busy, results := u.catalogSnapshot()
	scol := colTextDim
	if statusErr {
		scol = colRed
	} else if strings.HasPrefix(status, "Установлен") || strings.HasPrefix(status, "Популярные") {
		scol = colGreen
	}
	if busy && status == "" {
		status = "Загрузка..."
	}
	stX := l.catSrcCf.right + 16
	drawText(hdc, status, stX, l.catSrcMod.top, l.catList.right-stX, 34, u.fontSub, scol, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis|dtNoPrefix)

	list := l.catList
	if len(results) == 0 {
		if status == "" {
			drawText(hdc, "Введите название (можно по-русски: «содиум») и нажмите «НАЙТИ» · «ТОП» — популярные Fabric-моды · «ССЫЛКА / ID» — установка по ссылке", list.left, list.top+36, list.right-list.left, 20, u.fontSub, colTextMut, dtCenter|dtVCenter|dtSingleLine|dtEndEllipsis)
		}
		return
	}
	sd, _, _ := pSaveDC.Call(hdc)
	pIntersectClipRect.Call(hdc, uintptr(list.left-2), uintptr(list.top-4), uintptr(list.right+2), uintptr(list.bottom+2))
	for i, r := range results {
		y := list.top - int32(u.scroll) + int32(i)*l.rowStep
		if y+l.rowH < list.top-6 || y > list.bottom+6 {
			continue
		}
		u.drawModCard(hdc, list, y, r, "mod:"+strconv.Itoa(i), busy)
	}
	pRestoreDC.Call(hdc, sd)

	// полоса прокрутки
	total := int32(len(results))*l.rowStep - (l.rowStep - l.rowH)
	viewH := list.bottom - list.top
	if total > viewH {
		thumbH := int32(float32(viewH) * float32(viewH) / float32(total))
		if thumbH < 30 {
			thumbH = 30
		}
		maxScroll := total - viewH
		ty := list.top
		if maxScroll > 0 {
			ty += int32(float32(viewH-thumbH) * (u.scroll / float32(maxScroll)))
		}
		fillRound(hdc, list.right-3, list.top, 5, viewH, 2, colTrack)
		fillRound(hdc, list.right-3, ty, 5, thumbH, 2, colAccent)
	}
	drawText(hdc, "Клик по карточке — скачать в mods  ·  колесо мыши — прокрутка  ·  Enter — поиск  ·  Ctrl+V — вставка", list.left, list.bottom+4, list.right-list.left, 18, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
}
