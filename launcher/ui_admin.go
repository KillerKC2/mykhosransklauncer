package main

import (
	"fmt"
	"strconv"
	"strings"
	"time"
)

var adminRoleList = []string{"player", "developer", "cheat", "tester", "admin"}

func (u *UI) isAdmin() bool {
	return u.licensed && normalizeRole(u.licenseRole) == "admin"
}

// setFullscreen разворачивает лаунчер на весь экран (админ-ключ).
func (u *UI) setFullscreen() {
	if u.hwnd == 0 {
		return
	}
	sw, _, _ := pGetSystemMetrics.Call(0)
	sh, _, _ := pGetSystemMetrics.Call(1)
	if int32(sw) <= 0 || int32(sh) <= 0 {
		return
	}
	pSetWindowPos.Call(u.hwnd, 0, 0, 0, sw, sh, 0x0040) // SWP_SHOWWINDOW
}

type adminRects struct {
	exp       rect
	role      rect
	create    rect
	invite    rect
	inviteBox rect
	copyInv   rect
	refresh   rect
	list      rect
}

func (u *UI) adminLayout() adminRects {
	l := u.layout()
	c := l.content
	x, y, w := c.left, c.top, c.right-c.left
	// правая граница с отступом 16
	right := x + w - 16
	copyW, refW := int32(130), int32(120)
	return adminRects{
		exp:       rect{x + 16, y + 44, x + 206, y + 86},
		role:      rect{x + 218, y + 44, x + 468, y + 86},
		create:    rect{x + 480, y + 44, x + 660, y + 86},
		invite:    rect{x + 16, y + 120, x + 276, y + 160},
		inviteBox: rect{x + 284, y + 120, right - copyW - 8 - refW - 8, y + 160},
		copyInv:   rect{right - copyW - 8 - refW, y + 120, right - refW - 8, y + 160},
		refresh:   rect{right - refW, y + 120, right, y + 160},
		list:      rect{x, y + 182, x + w, c.bottom},
	}
}

func (u *UI) adminSnapshot() (keys []adminKey, status string, errFlag, busy bool, invite string) {
	u.adminMu.Lock()
	defer u.adminMu.Unlock()
	keys = append(keys, u.adminKeys...)
	return keys, u.adminStatus, u.adminErr, u.adminBusy, u.adminInviteURL
}

func (u *UI) adminRun(startMsg string, fn func(token string) (string, error)) {
	if !u.isAdmin() {
		return
	}
	token := storedLicenseKey()
	u.adminMu.Lock()
	if token == "" {
		u.adminStatus = "Админ-панель доступна только с онлайн админ-ключом"
		u.adminErr = true
		u.adminMu.Unlock()
		return
	}
	if u.adminBusy {
		u.adminMu.Unlock()
		return
	}
	u.adminBusy = true
	u.adminErr = false
	u.adminStatus = startMsg
	u.adminMu.Unlock()

	go func() {
		msg, err := fn(token)
		var keys []adminKey
		var listErr error
		if err == nil {
			keys, listErr = apiAdminList(token)
		}
		u.adminMu.Lock()
		u.adminBusy = false
		if err != nil {
			u.adminStatus = "Ошибка: " + err.Error()
			u.adminErr = true
		} else {
			if listErr == nil && keys != nil {
				u.adminKeys = keys
			}
			if msg != "" {
				u.adminStatus = msg
			} else {
				u.adminStatus = fmt.Sprintf("Ключей: %d", len(u.adminKeys))
			}
			u.adminErr = false
		}
		u.adminLastLoad = time.Now()
		u.adminMu.Unlock()
		if u.hwnd != 0 {
			pPostMessageW.Call(u.hwnd, wmAdminDone, 0, 0)
		}
	}()
}

func (u *UI) startAdminLoad() {
	u.adminRun("Загрузка ключей...", func(token string) (string, error) {
		return "", nil
	})
}

func (u *UI) pasteAdminExp() {
	text := strings.TrimSpace(clipboardText())
	var out []rune
	for _, r := range text {
		if (r >= '0' && r <= '9') || (r >= 'a' && r <= 'z') || (r >= 'A' && r <= 'Z') || r == '-' || r == '.' {
			out = append(out, r)
		}
	}
	if len(out) > 40 {
		out = out[:40]
	}
	u.adminExp = out
}

func (u *UI) adminRoleName() string {
	if u.adminRoleIdx < 0 || u.adminRoleIdx >= len(adminRoleList) {
		u.adminRoleIdx = 0
	}
	return roleDisplayName(adminRoleList[u.adminRoleIdx])
}

func (u *UI) adminCreateKey() {
	role := adminRoleList[u.adminRoleIdx%len(adminRoleList)]
	exp := strings.TrimSpace(string(u.adminExp))
	if exp == "" {
		exp = "forever"
	}
	u.adminRun("Создаю ключ...", func(token string) (string, error) {
		key, err := apiAdminCreate(token, exp, role)
		if err != nil {
			return "", err
		}
		return "Создан ключ: " + key + " (" + roleDisplayName(role) + ")", nil
	})
}

func (u *UI) adminInviteCreate() {
	u.adminRun("Создаю временную ссылку на 1 вход...", func(token string) (string, error) {
		url, expires, err := apiAdminInvite(token, 1440)
		if err != nil {
			return "", err
		}
		u.adminMu.Lock()
		u.adminInviteURL = url
		u.adminMu.Unlock()
		when := expires
		if t, e := time.Parse(time.RFC3339, expires); e == nil {
			when = t.Local().Format("02.01.2006 15:04")
		}
		return "Ссылка создана до " + when + " (одноразовая, до 4 ключей)", nil
	})
}

func (u *UI) adminCopyInvite() {
	u.adminMu.Lock()
	url := u.adminInviteURL
	u.adminMu.Unlock()
	if url == "" {
		return
	}
	if setClipboardText(url) {
		u.adminMu.Lock()
		u.adminStatus = "Ссылка скопирована в буфер обмена"
		u.adminErr = false
		u.adminMu.Unlock()
	}
}

func (u *UI) adminToggleKey(idx int) {
	keys := func() []adminKey {
		u.adminMu.Lock()
		defer u.adminMu.Unlock()
		return append([]adminKey(nil), u.adminKeys...)
	}()
	if idx < 0 || idx >= len(keys) {
		return
	}
	k := keys[idx]
	u.adminRun("Сохраняю...", func(token string) (string, error) {
		if err := apiAdminSetActive(token, k.Key, !k.Active); err != nil {
			return "", err
		}
		if k.Active {
			return "Ключ выключен: " + k.Key, nil
		}
		return "Ключ включён: " + k.Key, nil
	})
}

func (u *UI) adminCycleRole(idx int) {
	keys := func() []adminKey {
		u.adminMu.Lock()
		defer u.adminMu.Unlock()
		return append([]adminKey(nil), u.adminKeys...)
	}()
	if idx < 0 || idx >= len(keys) {
		return
	}
	k := keys[idx]
	next := "player"
	for i, r := range adminRoleList {
		if r == normalizeRole(k.Role) {
			next = adminRoleList[(i+1)%len(adminRoleList)]
			break
		}
	}
	u.adminRun("Меняю класс ключа...", func(token string) (string, error) {
		if err := apiAdminSetRole(token, k.Key, next); err != nil {
			return "", err
		}
		return "Класс ключа " + k.Key + " изменён на " + roleDisplayName(next), nil
	})
}

func (u *UI) adminDeleteKey(idx int) {
	keys := func() []adminKey {
		u.adminMu.Lock()
		defer u.adminMu.Unlock()
		return append([]adminKey(nil), u.adminKeys...)
	}()
	if idx < 0 || idx >= len(keys) {
		return
	}
	k := keys[idx]
	if u.adminDelArmed == nil {
		u.adminDelArmed = map[string]time.Time{}
	}
	if exp, ok := u.adminDelArmed[k.Key]; !ok || time.Now().After(exp) {
		u.adminDelArmed[k.Key] = time.Now().Add(4 * time.Second)
		u.adminMu.Lock()
		u.adminStatus = "Нажмите «Удалить» ещё раз, чтобы подтвердить удаление " + k.Key
		u.adminErr = false
		u.adminMu.Unlock()
		return
	}
	delete(u.adminDelArmed, k.Key)
	u.adminRun("Удаляю ключ...", func(token string) (string, error) {
		if err := apiAdminDelete(token, k.Key); err != nil {
			return "", err
		}
		return "Ключ удалён: " + k.Key, nil
	})
}

func (u *UI) adminCopyKey(idx int) {
	keys := func() []adminKey {
		u.adminMu.Lock()
		defer u.adminMu.Unlock()
		return append([]adminKey(nil), u.adminKeys...)
	}()
	if idx < 0 || idx >= len(keys) {
		return
	}
	if setClipboardText(keys[idx].Key) {
		u.adminMu.Lock()
		u.adminStatus = "Ключ скопирован: " + keys[idx].Key
		u.adminErr = false
		u.adminMu.Unlock()
	}
}

func (u *UI) handleAdminZone(id string) bool {
	switch id {
	case "admExp":
		u.focus = "admexp"
		return true
	case "admRole":
		u.focus = ""
		u.adminRoleIdx = (u.adminRoleIdx + 1) % len(adminRoleList)
		return true
	case "admCreate":
		u.focus = ""
		u.adminCreateKey()
		return true
	case "admInvite":
		u.focus = ""
		u.adminInviteCreate()
		return true
	case "admCopyInvite":
		u.adminCopyInvite()
		return true
	case "admRefresh":
		u.startAdminLoad()
		return true
	}
	parse := func(prefix string) (int, bool) {
		if !strings.HasPrefix(id, prefix) {
			return 0, false
		}
		n, err := strconv.Atoi(strings.TrimPrefix(id, prefix))
		return n, err == nil
	}
	if n, ok := parse("admToggle:"); ok {
		u.adminToggleKey(n)
		return true
	}
	if n, ok := parse("admRole:"); ok {
		u.adminCycleRole(n)
		return true
	}
	if n, ok := parse("admDel:"); ok {
		u.adminDeleteKey(n)
		return true
	}
	if n, ok := parse("admCopyKey:"); ok {
		u.adminCopyKey(n)
		return true
	}
	return false
}

func (u *UI) adminRowGeom(l adminRects, i int) (row, copyR, roleR, toggleR, delR rect) {
	y := l.list.top + 52 + int32(i)*48 - int32(u.adminScroll)
	row = rect{l.list.left + 8, y, l.list.right - 8, y + 42}
	const gap = int32(6)
	const copyW, roleW, toggleW, delW = int32(88), int32(72), int32(92), int32(82)
	groupW := copyW + roleW + toggleW + delW + gap*3
	ax := row.right - 10 - groupW
	copyR = rect{ax, y + 7, ax + copyW, y + 35}
	roleR = rect{copyR.right + gap, y + 7, copyR.right + gap + roleW, y + 35}
	toggleR = rect{roleR.right + gap, y + 7, roleR.right + gap + toggleW, y + 35}
	delR = rect{toggleR.right + gap, y + 7, toggleR.right + gap + delW, y + 35}
	return
}

func (u *UI) adminViewHeight(l adminRects) int32 {
	h := l.list.bottom - (l.list.top + 52)
	if h < 0 {
		h = 0
	}
	return h
}

func (u *UI) clampAdminScroll() {
	u.adminMu.Lock()
	n := len(u.adminKeys)
	u.adminMu.Unlock()
	l := u.adminLayout()
	total := int32(n) * 48
	maxScroll := total - u.adminViewHeight(l)
	if maxScroll < 0 {
		maxScroll = 0
	}
	if u.adminScrollTo < 0 {
		u.adminScrollTo = 0
	}
	if u.adminScrollTo > float32(maxScroll) {
		u.adminScrollTo = float32(maxScroll)
	}
}

func (u *UI) buildAdminZones() {
	l := u.adminLayout()
	u.zones = append(u.zones,
		zone{l.exp, "admExp"},
		zone{l.role, "admRole"},
		zone{l.create, "admCreate"},
		zone{l.invite, "admInvite"},
		zone{l.inviteBox, "admCopyInvite"},
		zone{l.copyInv, "admCopyInvite"},
		zone{l.refresh, "admRefresh"},
	)
	keys, _, _, _, _ := u.adminSnapshot()
	rowsTop := l.list.top + 52
	for i := range keys {
		row, copyR, roleR, toggleR, delR := u.adminRowGeom(l, i)
		if row.bottom < rowsTop || row.top > l.list.bottom {
			continue
		}
		u.zones = append(u.zones,
			zone{copyR, "admCopyKey:" + strconv.Itoa(i)},
			zone{roleR, "admRole:" + strconv.Itoa(i)},
			zone{toggleR, "admToggle:" + strconv.Itoa(i)},
			zone{delR, "admDel:" + strconv.Itoa(i)},
		)
	}
}

func (u *UI) drawAdmin(hdc uintptr, w, h int32) {
	l := u.adminLayout()
	keys, status, errFlag, busy, invite := u.adminSnapshot()

	// верхняя карточка управления
	top := rect{l.list.left, l.list.top - 174, l.list.right, l.list.top - 6}
	roundCard(hdc, top, 16, colBorder, colPanel, rgb(16, 18, 28))
	drawText(hdc, "АДМИН-ПАНЕЛЬ", top.left+16, top.top+6, 300, 20, u.fontTitle, colAccent, dtLeft|dtVCenter|dtSingleLine)
	drawText(hdc, "Ключи, приглашения и поддержка — всё прямо в лаунчере", top.left+180, top.top+6, top.right-top.left-200, 20, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)

	drawText(hdc, "СРОК ДЕЙСТВИЯ (forever или 2030-12-31)", l.exp.left, l.exp.top-20, 260, 16, u.fontLabel, colTextMut, dtLeft|dtVCenter|dtSingleLine)
	u.drawInput(hdc, l.exp, string(u.adminExp), "forever", u.focus == "admexp", u.fontValue, u.fontSub, "admExp")
	drawText(hdc, "КЛАСС НОВОГО КЛЮЧА", l.role.left, l.role.top-20, 240, 16, u.fontLabel, colTextMut, dtLeft|dtVCenter|dtSingleLine)
	u.drawButton(hdc, l.role, "Класс: "+u.adminRoleName(), "admRole", false)
	if busy {
		u.drawButton(hdc, l.create, "…", "admCreate", false)
	} else {
		u.drawButton(hdc, l.create, "СОЗДАТЬ КЛЮЧ", "admCreate", true)
	}

	if status != "" {
		col := colTextDim
		if errFlag {
			col = colRed
		}
		drawText(hdc, trimToWidth(hdc, status, u.fontSub, top.right-top.left-32), l.exp.left, top.top+94, top.right-top.left-32, 18, u.fontSub, col, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
	}

	u.drawButton(hdc, l.invite, "СОЗДАТЬ ССЫЛКУ НА 1 ВХОД (24ч)", "admInvite", false)
	// поле со ссылкой
	fillRound(hdc, l.inviteBox.left-1, l.inviteBox.top-1, l.inviteBox.right-l.inviteBox.left+2, l.inviteBox.bottom-l.inviteBox.top+2, 11, colBorder)
	fillRound(hdc, l.inviteBox.left, l.inviteBox.top, l.inviteBox.right-l.inviteBox.left, l.inviteBox.bottom-l.inviteBox.top, 10, colLogBg)
	shownLink := invite
	if shownLink == "" {
		shownLink = "ссылка появится здесь после создания"
	}
	drawText(hdc, trimToWidth(hdc, shownLink, u.fontSub, l.inviteBox.right-l.inviteBox.left-20), l.inviteBox.left+10, l.inviteBox.top, l.inviteBox.right-l.inviteBox.left-20, l.inviteBox.bottom-l.inviteBox.top, u.fontSub, colTextDim, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
	u.drawButton(hdc, l.copyInv, "КОПИРОВАТЬ", "admCopyInvite", false)
	u.drawButton(hdc, l.refresh, "ОБНОВИТЬ", "admRefresh", false)

	// список ключей
	roundCard(hdc, l.list, 14, colBorder, colPanel, rgb(16, 18, 28))
	drawText(hdc, "КЛЮЧИ", l.list.left+16, l.list.top+6, 120, 20, u.fontLabel, colAccent, dtLeft|dtVCenter|dtSingleLine)
	drawText(hdc, fmt.Sprintf("всего: %d", len(keys)), l.list.left+86, l.list.top+6, 200, 20, u.fontSub, colTextDim, dtLeft|dtVCenter|dtSingleLine)
	// заголовки колонок
	hdrY := l.list.top + 30
	drawText(hdc, "КЛЮЧ", l.list.left+18, hdrY, 210, 16, u.fontLabel, colTextMut, dtLeft|dtVCenter|dtSingleLine)
	drawText(hdc, "КЛАСС", l.list.left+230, hdrY, 100, 16, u.fontLabel, colTextMut, dtLeft|dtVCenter|dtSingleLine)
	drawText(hdc, "СТАТУС", l.list.left+334, hdrY, 84, 16, u.fontLabel, colTextMut, dtLeft|dtVCenter|dtSingleLine)
	drawText(hdc, "HWID", l.list.left+422, hdrY, 120, 16, u.fontLabel, colTextMut, dtLeft|dtVCenter|dtSingleLine)

	viewTop := l.list.top + 48
	viewBottom := l.list.bottom - 6
	if viewBottom > viewTop {
		sd, _, _ := pSaveDC.Call(hdc)
		pIntersectClipRect.Call(hdc, uintptr(l.list.left+4), uintptr(viewTop), uintptr(l.list.right-4), uintptr(viewBottom))
		if len(keys) == 0 {
			msg := "Ключей пока нет или загрузка..."
			if busy {
				msg = "Загрузка ключей..."
			}
			drawText(hdc, msg, l.list.left, viewTop+30, l.list.right-l.list.left, 22, u.fontSub, colTextMut, dtCenter|dtVCenter|dtSingleLine)
		}
		for i, k := range keys {
			row, copyR, roleR, toggleR, delR := u.adminRowGeom(l, i)
			if row.bottom < viewTop-2 || row.top > viewBottom+2 {
				continue
			}
			fillRound(hdc, row.left, row.top, row.right-row.left, row.bottom-row.top, 10, colCard)
			fillRound(hdc, row.left+1, row.top+1, row.right-row.left-2, row.bottom-row.top-2, 9, mixColor(colCard, colPanelHi, 0.3))
			drawText(hdc, trimToWidth(hdc, k.Key, u.fontLog, 210), row.left+10, row.top, 210, row.bottom-row.top, u.fontLog, colText, dtLeft|dtVCenter|dtSingleLine)
			drawText(hdc, roleDisplayName(k.Role), row.left+230, row.top, 96, row.bottom-row.top, u.fontSub, colTextDim, dtLeft|dtVCenter|dtSingleLine)
			stTxt, stCol := "включён", colGreen
			if !k.Active {
				stTxt, stCol = "выключен", colRed
			}
			drawText(hdc, stTxt, row.left+334, row.top, 84, row.bottom-row.top, u.fontSub, stCol, dtLeft|dtVCenter|dtSingleLine)
			hw := k.HWID
			if hw == "" {
				hw = "—"
			}
			hwW := copyR.left - (row.left + 424) - 6
			if hwW > 30 {
				drawText(hdc, trimToWidth(hdc, hw, u.fontSub, hwW), row.left+424, row.top, hwW, row.bottom-row.top, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine)
			}
			u.drawButton(hdc, copyR, "КОПИЯ", "admCopyKey:"+strconv.Itoa(i), false)
			u.drawButton(hdc, roleR, "КЛАСС", "admRole:"+strconv.Itoa(i), false)
			toggleLabel := "ВЫКЛ"
			if !k.Active {
				toggleLabel = "ВКЛ"
			}
			u.drawButton(hdc, toggleR, toggleLabel, "admToggle:"+strconv.Itoa(i), false)
			delLabel := "УДАЛИТЬ"
			if exp, ok := u.adminDelArmed[k.Key]; ok && time.Now().Before(exp) {
				delLabel = "ТОЧНО?"
			}
			u.drawButton(hdc, delR, delLabel, "admDel:"+strconv.Itoa(i), false)
		}
		pRestoreDC.Call(hdc, sd)

		// полоса прокрутки
		total := int32(len(keys)) * 48
		viewH := viewBottom - viewTop
		if total > viewH && viewH > 0 {
			thumbH := int32(float32(viewH) * float32(viewH) / float32(total))
			if thumbH < 30 {
				thumbH = 30
			}
			maxScroll := total - viewH
			ty := viewTop
			if maxScroll > 0 {
				ty += int32(float32(viewH-thumbH) * (u.adminScroll / float32(maxScroll)))
			}
			fillRound(hdc, l.list.right-5, viewTop, 4, viewH, 2, colTrack)
			fillRound(hdc, l.list.right-5, ty, 4, thumbH, 2, colAccent)
		}
	}
}
