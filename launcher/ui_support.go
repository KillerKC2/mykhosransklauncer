package main

import (
	"fmt"
	"strings"
	"time"
)

type supportRects struct {
	tickets rect
	thread  rect
	input   rect
	send    rect
	refresh rect
}

func (u *UI) supportLayout() supportRects {
	l := u.layout()
	c := l.content
	x, y, w, h := c.left, c.top, c.right-c.left, c.bottom-c.top
	refW := int32(126)
	if u.isAdmin() {
		tw := int32(300)
		if w < 720 {
			tw = 230
		}
		tickets := rect{x, y + 38, x + tw, y + h}
		tx := x + tw + 14
		input := rect{tx, y + h - 44, x + w - 132, y + h}
		send := rect{x + w - 124, y + h - 44, x + w, y + h}
		thread := rect{tx, y + 38, x + w, y + h - 56}
		refresh := rect{x + w - refW, y, x + w, y + 30}
		return supportRects{tickets: tickets, thread: thread, input: input, send: send, refresh: refresh}
	}
	thread := rect{x, y + 38, x + w, y + h - 56}
	input := rect{x, y + h - 44, x + w - 132, y + h}
	send := rect{x + w - 124, y + h - 44, x + w, y + h}
	refresh := rect{x + w - refW, y, x + w, y + 30}
	return supportRects{thread: thread, input: input, send: send, refresh: refresh}
}

func (u *UI) supportSnapshot() (msgs []supportMsg, tickets []supportTicket, ticket, nick, status string, errFlag, busy bool) {
	u.supportMu.Lock()
	defer u.supportMu.Unlock()
	msgs = append(msgs, u.supportMsgs...)
	tickets = append(tickets, u.supportTickets...)
	return msgs, tickets, u.supportTicket, u.supportNick, u.supportStatus, u.supportErr, u.supportBusy
}

func (u *UI) clampSupportScroll() {
	u.supportScroll = 0
	u.supportScrollTo = 0
}

func (u *UI) enterSupport() {
	u.focus = ""
	u.supportScroll, u.supportScrollTo = 0, 0
	u.supportLastPoll = time.Time{}
	u.supportMu.Lock()
	u.supportMsgs = nil
	u.supportTickets = nil
	u.supportTicket = ""
	u.supportNick = ""
	u.supportStatus = "Подключение к поддержке..."
	u.supportErr = false
	u.supportMu.Unlock()
	if u.isAdmin() {
		u.supportAdminRefreshAsync(true)
	} else {
		u.supportPullUserAsync(true)
	}
}

func (u *UI) maybePollSupport() {
	if u.screen != scrSupport {
		return
	}
	now := time.Now()
	if now.Sub(u.supportLastPoll) < 4*time.Second {
		return
	}
	u.supportLastPoll = now
	if u.isAdmin() {
		u.supportAdminRefreshAsync(false)
	} else {
		u.supportPullUserAsync(false)
	}
}

func (u *UI) supportPostDone() {
	if u.hwnd != 0 {
		pPostMessageW.Call(u.hwnd, wmSupportDone, 0, 0)
	}
}

func (u *UI) supportPullUserAsync(show bool) {
	u.supportMu.Lock()
	if u.supportBusy {
		u.supportMu.Unlock()
		return
	}
	u.supportBusy = true
	if show {
		u.supportStatus = "Загрузка сообщений..."
		u.supportErr = false
	}
	u.supportMu.Unlock()

	go func() {
		ticket, msgs, err := apiSupportPull(machineHWID())
		u.supportMu.Lock()
		u.supportBusy = false
		if err != nil {
			if show {
				u.supportStatus = "Ошибка: " + err.Error()
				u.supportErr = true
			}
		} else {
			u.supportMsgs = msgs
			u.supportTicket = ticket
			if show || len(msgs) > 0 {
				u.supportStatus = fmt.Sprintf("Сообщений: %d", len(msgs))
				u.supportErr = false
			}
		}
		u.supportMu.Unlock()
		u.supportPostDone()
	}()
}

func (u *UI) supportAdminRefreshAsync(show bool) {
	if !u.isAdmin() {
		return
	}
	token := storedLicenseKey()
	if token == "" {
		return
	}
	u.supportMu.Lock()
	if u.supportBusy {
		u.supportMu.Unlock()
		return
	}
	u.supportBusy = true
	if show {
		u.supportStatus = "Загрузка обращений..."
		u.supportErr = false
	}
	selected := u.supportTicket
	u.supportMu.Unlock()

	go func() {
		tickets, err := apiAdminSupportList(token)
		var msgs []supportMsg
		var nick string
		chosen := selected
		if err == nil {
			if chosen == "" && len(tickets) > 0 {
				chosen = tickets[0].Ticket
			}
			if chosen != "" {
				msgs, nick, err = apiAdminSupportMessages(token, chosen)
			}
		}
		u.supportMu.Lock()
		u.supportBusy = false
		if err != nil {
			if show {
				u.supportStatus = "Ошибка: " + err.Error()
				u.supportErr = true
			}
		} else {
			u.supportTickets = tickets
			if chosen != "" {
				u.supportTicket = chosen
				u.supportMsgs = msgs
				if nick != "" {
					u.supportNick = nick
				}
			}
			if show || u.supportStatus == "" {
				u.supportStatus = fmt.Sprintf("Обращений: %d · выбрано: %d", len(tickets), len(msgs))
				u.supportErr = false
			}
		}
		u.supportMu.Unlock()
		u.supportPostDone()
	}()
}

func (u *UI) supportOpenTicket(ticket string) {
	if !u.isAdmin() || ticket == "" {
		return
	}
	token := storedLicenseKey()
	if token == "" {
		return
	}
	u.supportMu.Lock()
	u.supportTicket = ticket
	u.supportNick = ""
	u.supportMsgs = nil
	u.supportStatus = "Загрузка переписки..."
	u.supportErr = false
	u.supportBusy = true
	u.supportMu.Unlock()

	go func() {
		msgs, nick, err := apiAdminSupportMessages(token, ticket)
		u.supportMu.Lock()
		u.supportBusy = false
		if err != nil {
			u.supportStatus = "Ошибка: " + err.Error()
			u.supportErr = true
		} else {
			u.supportMsgs = msgs
			u.supportNick = nick
			u.supportStatus = fmt.Sprintf("Сообщений: %d", len(msgs))
			u.supportErr = false
		}
		u.supportMu.Unlock()
		u.supportPostDone()
	}()
}

func (u *UI) pasteSupportInput() {
	text := clipboardText()
	var out []rune
	for _, r := range text {
		if r == '\r' || r == '\n' {
			r = ' '
		}
		if r >= 32 {
			out = append(out, r)
		}
	}
	if len(out) > 1000 {
		out = out[:1000]
	}
	u.supportInput = out
}

func (u *UI) sendSupportCurrent() {
	text := strings.TrimSpace(string(u.supportInput))
	if text == "" {
		return
	}
	if u.isAdmin() {
		token := storedLicenseKey()
		u.supportMu.Lock()
		ticket := u.supportTicket
		u.supportMu.Unlock()
		if token == "" || ticket == "" {
			u.supportMu.Lock()
			u.supportStatus = "Выберите обращение в списке слева"
			u.supportErr = true
			u.supportMu.Unlock()
			return
		}
		u.supportInput = nil
		u.supportMu.Lock()
		u.supportBusy = true
		u.supportStatus = "Отправляю ответ..."
		u.supportErr = false
		u.supportMu.Unlock()
		go func() {
			err := apiAdminSupportReply(token, ticket, text)
			var msgs []supportMsg
			if err == nil {
				msgs, _, err = apiAdminSupportMessages(token, ticket)
			}
			u.supportMu.Lock()
			u.supportBusy = false
			if err != nil {
				u.supportStatus = "Ошибка: " + err.Error()
				u.supportErr = true
			} else {
				u.supportMsgs = msgs
				u.supportStatus = "Ответ отправлен — игрок увидит его в лаунчере"
				u.supportErr = false
			}
			u.supportMu.Unlock()
			u.supportPostDone()
		}()
		return
	}

	hwid := machineHWID()
	nick := strings.TrimSpace(string(u.nick))
	if nick == "" {
		nick = u.cfg.Nickname
	}
	if nick == "" {
		nick = "Игрок"
	}
	u.supportInput = nil
	u.supportMu.Lock()
	u.supportBusy = true
	u.supportStatus = "Отправляю сообщение..."
	u.supportErr = false
	u.supportMu.Unlock()
	go func() {
		ticket, msgs, err := apiSupportSend(hwid, nick, text)
		u.supportMu.Lock()
		u.supportBusy = false
		if err != nil {
			u.supportStatus = "Ошибка: " + err.Error()
			u.supportErr = true
		} else {
			u.supportMsgs = msgs
			u.supportTicket = ticket
			u.supportStatus = "Сообщение отправлено. Ответ появится здесь."
			u.supportErr = false
		}
		u.supportMu.Unlock()
		u.supportPostDone()
	}()
}

func (u *UI) handleSupportZone(id string) bool {
	switch id {
	case "supInput":
		u.focus = "support"
		return true
	case "supSend":
		u.focus = ""
		u.sendSupportCurrent()
		return true
	case "supRefresh":
		u.supportLastPoll = time.Time{}
		if u.isAdmin() {
			u.supportAdminRefreshAsync(true)
		} else {
			u.supportPullUserAsync(true)
		}
		return true
	}
	if strings.HasPrefix(id, "supTicket:") {
		u.supportOpenTicket(strings.TrimPrefix(id, "supTicket:"))
		return true
	}
	return false
}

func (u *UI) supportTicketGeom(l supportRects, i int) rect {
	y := l.tickets.top + 36 + int32(i)*62
	return rect{l.tickets.left + 8, y, l.tickets.right - 8, y + 56}
}

func (u *UI) buildSupportZones() {
	l := u.supportLayout()
	u.zones = append(u.zones,
		zone{l.input, "supInput"},
		zone{l.send, "supSend"},
		zone{l.refresh, "supRefresh"},
	)
	if !u.isAdmin() {
		return
	}
	_, tickets, _, _, _, _, _ := u.supportSnapshot()
	for i, t := range tickets {
		r := u.supportTicketGeom(l, i)
		if r.top >= l.tickets.top && r.bottom <= l.tickets.bottom+2 {
			u.zones = append(u.zones, zone{r, "supTicket:" + t.Ticket})
		}
	}
}

func wrapSupportLines(hdc uintptr, text string, font uintptr, maxW int32) []string {
	if maxW < 40 {
		maxW = 40
	}
	var out []string
	for _, para := range strings.Split(strings.ReplaceAll(text, "\r", ""), "\n") {
		runes := []rune(para)
		if len(runes) == 0 {
			out = append(out, "")
			continue
		}
		cur := make([]rune, 0, len(runes))
		for _, r := range runes {
			cur = append(cur, r)
			if textWidth(hdc, string(cur), font) > maxW {
				if len(cur) > 1 {
					out = append(out, string(cur[:len(cur)-1]))
					cur = append(cur[:0], r)
				} else {
					out = append(out, string(cur))
					cur = cur[:0]
				}
			}
		}
		if len(cur) > 0 {
			out = append(out, string(cur))
		}
	}
	if len(out) == 0 {
		out = []string{""}
	}
	return out
}

type supportBlock struct {
	lines  []string
	header string
	admin  bool
	height int32
}

func (u *UI) drawSupportBlocks(hdc uintptr, area rect, msgs []supportMsg) {
	viewW := area.right - area.left
	viewH := area.bottom - area.top
	if viewW < 80 || viewH < 40 {
		return
	}
	if len(msgs) == 0 {
		drawText(hdc, "Сообщений пока нет. Напишите в поддержку — администратор ответит здесь.", area.left, area.top+24, viewW, 22, u.fontSub, colTextMut, dtCenter|dtVCenter|dtSingleLine|dtEndEllipsis)
		return
	}
	maxTextW := viewW - 36
	blocks := make([]supportBlock, 0, len(msgs))
	for _, m := range msgs {
		lines := wrapSupportLines(hdc, m.Text, u.fontSub, maxTextW)
		when := ""
		if m.CreatedMS > 0 {
			when = time.UnixMilli(m.CreatedMS).Local().Format("02.01 15:04")
		}
		who := m.Author
		isAdmin := m.Sender == "admin"
		if isAdmin {
			who = "Поддержка"
		}
		if who == "" {
			who = "Игрок"
		}
		hdr := who
		if when != "" {
			hdr += " · " + when
		}
		hgt := int32(14+len(lines)*17+12)
		blocks = append(blocks, supportBlock{lines: lines, header: hdr, admin: isAdmin, height: hgt})
	}
	// показываем последние сообщения, которые помещаются в область
	total := int32(0)
	start := len(blocks)
	for i := len(blocks) - 1; i >= 0; i-- {
		if total+blocks[i].height+8 > viewH && start < len(blocks) {
			break
		}
		total += blocks[i].height + 8
		start = i
	}
	y := area.top
	sd, _, _ := pSaveDC.Call(hdc)
	pIntersectClipRect.Call(hdc, uintptr(area.left), uintptr(area.top), uintptr(area.right), uintptr(area.bottom))
	for _, b := range blocks[start:] {
		boxH := b.height
		bg := rgb(20, 24, 38)
		bord := colBorder
		if b.admin {
			bg = rgb(16, 29, 48)
			bord = rgb(42, 92, 156)
		}
		fillRound(hdc, area.left, y, viewW, boxH, 10, bord)
		fillRound(hdc, area.left+1, y+1, viewW-2, boxH-2, 9, bg)
		hcol := colTextDim
		if b.admin {
			hcol = rgb(120, 180, 255)
		}
		drawText(hdc, trimToWidth(hdc, b.header, u.fontLabel, viewW-24), area.left+12, y+5, viewW-24, 14, u.fontLabel, hcol, dtLeft|dtVCenter|dtSingleLine)
		ly := y + 16
		for _, ln := range b.lines {
			drawText(hdc, ln, area.left+12, ly, viewW-24, 17, u.fontSub, colText, dtLeft|dtVCenter|dtSingleLine|dtNoPrefix)
			ly += 17
		}
		y += boxH + 8
	}
	pRestoreDC.Call(hdc, sd)
}

func (u *UI) drawSupport(hdc uintptr, w, h int32) {
	l := u.supportLayout()
	msgs, tickets, ticket, nick, status, errFlag, busy := u.supportSnapshot()

	drawText(hdc, "ПОДДЕРЖКА", l.thread.left, l.refresh.top, 280, 24, u.fontTitle, colAccent, dtLeft|dtVCenter|dtSingleLine)
	subtitle := "Опишите проблему — сообщение уйдёт администратору, ответ появится здесь"
	if u.isAdmin() {
		subtitle = "Обращения игроков · выберите диалог слева и ответьте"
	}
	subW := l.refresh.left - l.thread.left - 16
	if subW > 80 {
		drawText(hdc, trimToWidth(hdc, subtitle, u.fontSub, subW), l.thread.left+150, l.refresh.top, subW, 24, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
	}
	u.drawButton(hdc, l.refresh, "ОБНОВИТЬ", "supRefresh", false)

	if u.isAdmin() {
		// список тикетов
		roundCard(hdc, l.tickets, 14, colBorder, colPanel, rgb(16, 18, 28))
		drawText(hdc, "ОБРАЩЕНИЯ", l.tickets.left+14, l.tickets.top+8, 160, 20, u.fontLabel, colAccent, dtLeft|dtVCenter|dtSingleLine)
		drawText(hdc, fmt.Sprintf("%d", len(tickets)), l.tickets.right-60, l.tickets.top+8, 46, 20, u.fontSub, colTextDim, dtRight|dtVCenter|dtSingleLine)
		if len(tickets) == 0 {
			drawText(hdc, "Обращений пока нет", l.tickets.left, l.tickets.top+70, l.tickets.right-l.tickets.left, 22, u.fontSub, colTextMut, dtCenter|dtVCenter|dtSingleLine)
		}
		sd, _, _ := pSaveDC.Call(hdc)
		pIntersectClipRect.Call(hdc, uintptr(l.tickets.left), uintptr(l.tickets.top+32), uintptr(l.tickets.right), uintptr(l.tickets.bottom))
		for i, t := range tickets {
			r := u.supportTicketGeom(l, i)
			if r.top >= l.tickets.bottom {
				break
			}
			sel := t.Ticket == ticket
			bord := colBorder
			bg := colCard
			if sel {
				bord = colAccent
				bg = mixColor(colCard, colAccent, 0.18)
			}
			fillRound(hdc, r.left, r.top, r.right-r.left, r.bottom-r.top, 10, bord)
			fillRound(hdc, r.left+1, r.top+1, r.right-r.left-2, r.bottom-r.top-2, 9, bg)
			name := t.Nick
			if name == "" {
				name = "Игрок"
			}
			drawText(hdc, trimToWidth(hdc, name, u.fontBtnSm, r.right-r.left-56), r.left+10, r.top+5, r.right-r.left-56, 18, u.fontBtnSm, colText, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
			if t.Unread > 0 {
				badgeW := int32(34)
				fillRound(hdc, r.right-badgeW-8, r.top+5, badgeW, 18, 9, colAccent)
				drawText(hdc, fmt.Sprintf("%d", t.Unread), r.right-badgeW-8, r.top+5, badgeW, 18, u.fontLabel, colDark, dtCenter|dtVCenter|dtSingleLine)
			}
			drawText(hdc, trimToWidth(hdc, t.Ticket, u.fontSub, r.right-r.left-20), r.left+10, r.top+23, r.right-r.left-20, 14, u.fontSub, colTextMut, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
			drawText(hdc, trimToWidth(hdc, t.Last, u.fontSub, r.right-r.left-20), r.left+10, r.top+37, r.right-r.left-20, 15, u.fontSub, colTextDim, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis|dtNoPrefix)
		}
		pRestoreDC.Call(hdc, sd)
	}

	// панель переписки
	roundCard(hdc, l.thread, 14, colBorder, colPanel, rgb(16, 18, 28))
	thread := rect{l.thread.left + 10, l.thread.top + 8, l.thread.right - 10, l.thread.bottom - 4}
	if u.isAdmin() && ticket != "" {
		who := nick
		if who == "" {
			who = "Игрок"
		}
		drawText(hdc, trimToWidth(hdc, who+"  ·  "+ticket, u.fontLabel, thread.right-thread.left), thread.left, thread.top, thread.right-thread.left, 18, u.fontLabel, colTextDim, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
		thread.top += 20
	}
	u.drawSupportBlocks(hdc, thread, msgs)

	placeholder := "Напишите сообщение в поддержку..."
	if u.isAdmin() {
		placeholder = "Ответ игроку..."
		if ticket == "" {
			placeholder = "Выберите обращение слева..."
		}
	}
	u.drawInput(hdc, l.input, string(u.supportInput), placeholder, u.focus == "support", u.fontValue, u.fontSub, "supInput")
	if busy {
		u.drawButton(hdc, l.send, "…", "supSend", false)
	} else {
		u.drawButton(hdc, l.send, "ОТПРАВИТЬ", "supSend", true)
	}
	if status != "" {
		col := colTextMut
		if errFlag {
			col = colRed
		}
		statusW := l.refresh.left - l.thread.left - 16
		if statusW > 80 {
			drawText(hdc, trimToWidth(hdc, status, u.fontSub, statusW), l.thread.left, l.refresh.top, statusW, 24, u.fontSub, col, dtLeft|dtVCenter|dtSingleLine|dtEndEllipsis)
		}
	}
}
