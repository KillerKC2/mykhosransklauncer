package main

import (
	"fmt"
	"math"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
	"sync"
	"syscall"
	"time"
	"unsafe"
)

const (
	appNameCyr = "Мухосранск лаунчер"
	appNameEn  = "Mukhosransk Launcher"
)

var (
	user32   = syscall.NewLazyDLL("user32.dll")
	gdi32    = syscall.NewLazyDLL("gdi32.dll")
	kernel32 = syscall.NewLazyDLL("kernel32.dll")

	pSetProcessDPIAware     = user32.NewProc("SetProcessDPIAware")
	pRegisterClassExW       = user32.NewProc("RegisterClassExW")
	pCreateWindowExW        = user32.NewProc("CreateWindowExW")
	pShowWindow             = user32.NewProc("ShowWindow")
	pUpdateWindow           = user32.NewProc("UpdateWindow")
	pGetMessageW            = user32.NewProc("GetMessageW")
	pTranslateMessage       = user32.NewProc("TranslateMessage")
	pDispatchMessageW       = user32.NewProc("DispatchMessageW")
	pPostMessageW           = user32.NewProc("PostMessageW")
	pDefWindowProcW         = user32.NewProc("DefWindowProcW")
	pPostQuitMessage        = user32.NewProc("PostQuitMessage")
	pSetTimer               = user32.NewProc("SetTimer")
	pInvalidateRect         = user32.NewProc("InvalidateRect")
	pGetClientRect          = user32.NewProc("GetClientRect")
	pBeginPaint             = user32.NewProc("BeginPaint")
	pEndPaint               = user32.NewProc("EndPaint")
	pFillRect               = user32.NewProc("FillRect")
	pDrawTextW              = user32.NewProc("DrawTextW")
	pSetCursor              = user32.NewProc("SetCursor")
	pLoadCursorW            = user32.NewProc("LoadCursorW")
	pAdjustWindowRectEx     = user32.NewProc("AdjustWindowRectEx")
	pGetSystemMetrics       = user32.NewProc("GetSystemMetrics")
	pGetKeyState            = user32.NewProc("GetKeyState")
	pOpenClipboard          = user32.NewProc("OpenClipboard")
	pCloseClipboard         = user32.NewProc("CloseClipboard")
	pGetClipboardData       = user32.NewProc("GetClipboardData")
	pGlobalLock             = kernel32.NewProc("GlobalLock")
	pGlobalUnlock           = kernel32.NewProc("GlobalUnlock")
	pGetModuleHandleW       = kernel32.NewProc("GetModuleHandleW")
	pCreateCompatibleDC     = gdi32.NewProc("CreateCompatibleDC")
	pCreateCompatibleBitmap = gdi32.NewProc("CreateCompatibleBitmap")
	pSelectObject           = gdi32.NewProc("SelectObject")
	pBitBlt                 = gdi32.NewProc("BitBlt")
	pDeleteObject           = gdi32.NewProc("DeleteObject")
	pDeleteDC               = gdi32.NewProc("DeleteDC")
	pCreateSolidBrush       = gdi32.NewProc("CreateSolidBrush")
	pCreateFontW            = gdi32.NewProc("CreateFontW")
	pSetTextColor           = gdi32.NewProc("SetTextColor")
	pSetBkMode              = gdi32.NewProc("SetBkMode")
	pRoundRect              = gdi32.NewProc("RoundRect")
	pGetStockObject         = gdi32.NewProc("GetStockObject")
	pGetTextExtentPoint32W  = gdi32.NewProc("GetTextExtentPoint32W")
	pGradientFill           = msimg32.NewProc("GradientFill")
	pSaveDC                 = gdi32.NewProc("SaveDC")
	pRestoreDC              = gdi32.NewProc("RestoreDC")
	pIntersectClipRect      = gdi32.NewProc("IntersectClipRect")
	pSetWindowPos           = user32.NewProc("SetWindowPos")
	pSetClipboardData       = user32.NewProc("SetClipboardData")
	pEmptyClipboard         = user32.NewProc("EmptyClipboard")
	pGlobalAlloc            = kernel32.NewProc("GlobalAlloc")
)

type rect struct{ left, top, right, bottom int32 }
type point struct{ x, y int32 }
type msg struct {
	hwnd    uintptr
	message uint32
	wParam  uintptr
	lParam  uintptr
	time    uint32
	pt      point
}
type paintStruct struct {
	hdc         uintptr
	fErase      int32
	rcPaint     rect
	fRestore    int32
	fIncUpdate  int32
	rgbReserved [32]byte
}
type minMaxInfo struct {
	reserved     point
	maxSize      point
	maxPosition  point
	minTrackSize point
	maxTrackSize point
}
type wndClassEx struct {
	cbSize        uint32
	style         uint32
	lpfnWndProc   uintptr
	cbClsExtra    int32
	cbWndExtra    int32
	hInstance     uintptr
	hIcon         uintptr
	hCursor       uintptr
	hbrBackground uintptr
	lpszMenuName  *uint16
	lpszClassName *uint16
	hIconSm       uintptr
}

const (
	clientW = 1180
	clientH = 760
	minW    = 900
	minH    = 600

	headerH  = 92
	sidebarW = 232
	padX     = 24

	wmDestroy       = 0x0002
	wmSize          = 0x0005
	wmPaint         = 0x000F
	wmClose         = 0x0010
	wmEraseBkg      = 0x0014
	wmSetCursor     = 0x0020
	wmGetMinMaxInfo = 0x0024
	wmKeyDown       = 0x0100
	wmKeyUp         = 0x0101
	wmChar          = 0x0102
	wmTimer         = 0x0113
	wmLButtonDown   = 0x0201
	wmLButtonUp     = 0x0202
	wmMouseMove     = 0x0200
	wmMouseWheel    = 0x020A
	wmKeyDone       = 0x8001 // WM_APP+1: завершена проверка ключа активации
	wmAdminDone     = 0x8002 // WM_APP+2: завершена операция админ-панели
	wmSupportDone   = 0x8003 // WM_APP+3: завершена операция поддержки

	wsOverlapped  = 0x00000000
	wsCaption     = 0x00C00000
	wsSysMenu     = 0x00080000
	wsThickFrame  = 0x00040000
	wsMinimizeBox = 0x00020000
	wsMaximizeBox = 0x00010000
	wsVisible     = 0x10000000
	wsExAppWindow = 0x00040000

	swShowMaximized = 3

	dtLeft        = 0x00000000
	dtCenter      = 0x00000001
	dtRight       = 0x00000002
	dtVCenter     = 0x00000004
	dtWordBreak   = 0x00000010
	dtSingleLine  = 0x00000020
	dtEndEllipsis = 0x00008000
	dtNoPrefix    = 0x00000800

	idcHand   = 32649
	vkCtrl    = 0x11
	vkV       = 0x56
	vkReturn  = 0x0D
	vkEscape  = 0x1B
	vkBack    = 0x08
	cfUnicode = 13
)

const (
	scrMain = iota
	scrActivation
	scrSettings
	scrMods
	scrUpdates
	scrAdmin
	scrSupport
)

// Палитра нового лаунчера: тёмный графит + ржаво-красный акцент (в тон логотипу)
var (
	colBgTop    = rgb(16, 18, 28)
	colBgBottom = rgb(8, 9, 14)
	colPanel    = rgb(20, 22, 33)
	colPanelHi  = rgb(26, 29, 43)
	colCard     = rgb(27, 30, 45)
	colCardHi   = rgb(36, 41, 60)
	colBorder   = rgb(48, 53, 76)
	colBorderHi = rgb(74, 82, 112)
	colTrack    = rgb(32, 35, 52)
	colAccent   = rgb(236, 84, 48)
	colAccentHi = rgb(255, 128, 86)
	colAccent2  = rgb(255, 190, 92)
	colBlue     = rgb(84, 142, 255)
	colGreen    = rgb(80, 226, 130)
	colRed      = rgb(248, 113, 113)
	colText     = rgb(244, 246, 252)
	colTextDim  = rgb(166, 172, 196)
	colTextMut  = rgb(108, 114, 140)
	colDark     = rgb(12, 13, 20)
	colLogBg    = rgb(11, 12, 19)
	colLogLine  = rgb(176, 182, 204)
	colMainBg   = rgb(11, 12, 18)
)

func rgb(r, g, b uint32) uint32 { return r | g<<8 | b<<16 }

func mixColor(c1, c2 uint32, t float32) uint32 {
	if t <= 0 {
		return c1
	}
	if t >= 1 {
		return c2
	}
	r1, g1, b1 := float32(c1&0xFF), float32((c1>>8)&0xFF), float32((c1>>16)&0xFF)
	r2, g2, b2 := float32(c2&0xFF), float32((c2>>8)&0xFF), float32((c2>>16)&0xFF)
	r := uint32(r1 + (r2-r1)*t)
	g := uint32(g1 + (g2-g1)*t)
	b := uint32(b1 + (b2-b1)*t)
	return r | g<<8 | b<<16
}

type zone struct {
	r  rect
	id string
}

type uiLayout struct {
	w, h    int32
	header  rect
	sidebar rect
	content rect

	// главная
	hero         rect
	nickField    rect
	ramZone      rect
	ramSlider    rect
	play         rect
	playNoClient rect
	stopBtn      rect
	ipBtn        rect
	logPanel     rect

	// настройки
	profileCard rect
	licenseCard rect
	foldersCard rect
	githubCard  rect
	repoField   rect
	unlink      rect
	gamedir     rect
	modsdir     rect
	checkUpd    rect
	applyUpd    rect
	skinCard    rect
	skinPick    rect
	skinClear   rect
	skinFolder  rect

	// активация
	actCard  rect
	keyField rect
	actBtn   rect
	pasteBtn rect

	// каталог
	catSearch rect
	catFind   rect
	catRef    rect
	catTop    rect
	catSrcMod rect
	catSrcCf  rect
	catList   rect
	rowH      int32
	rowStep   int32

	// обновления (вкладка «Обновления»)
	updRefresh rect
	chPanel    rect

	// шапка
	updateBtn rect
	verPill   rect
	licPill   rect
}

type UI struct {
	hwnd uintptr
	cfg  *Config
	eng  *Engine
	w, h int32

	// ввод
	nick        []rune
	ramMB       int
	repoBuf     []rune
	focus       string
	mouseX      int32
	mouseY      int32
	hover       string
	anims       map[string]float32
	draggingRAM bool

	// экраны и анимации
	screen    int
	trans     float32
	timeSec   float64
	lastTick  time.Time
	dt        float32
	tick      int
	animTick  int
	lastHover string

	// кэш кадра: постоянный задний буфер и статичный фон (пересоздаются при ресайзе)
	bufDC, bufBmp uintptr
	bgDC, bgBmp   uintptr
	bufW, bufH    int32
	bgW, bgH      int32

	// лицензия
	licensed    bool
	licenseExp  time.Time
	licenseID   string
	licenseRole string
	keyInput   []rune
	keyMsg     string
	keyMsgErr  bool
	licMsg     string
	keyMu      sync.Mutex
	keyBusy    bool
	keyResult  *License
	keyResErr  string

	// админ-панель (админ-ключ)
	adminMu         sync.Mutex
	adminKeys       []adminKey
	adminStatus     string
	adminErr        bool
	adminBusy       bool
	adminInviteURL  string
	adminExp        []rune
	adminRoleIdx    int
	adminScroll     float32
	adminScrollTo   float32
	adminDelArmed   map[string]time.Time
	adminLastLoad   time.Time

	// поддержка (чат с администратором)
	supportMu         sync.Mutex
	supportMsgs       []supportMsg
	supportTickets    []supportTicket
	supportTicket     string
	supportNick       string
	supportStatus     string
	supportErr        bool
	supportBusy       bool
	supportInput      []rune
	supportScroll     float32
	supportScrollTo   float32
	supportLastPoll   time.Time

	// скин игрока
	skinMu     sync.Mutex
	skinMsg    string
	skinMsgErr bool
	skinBusy   bool

	// каталог модов
	catMu        sync.Mutex
	catSource    int
	catSearch    []rune
	catResults   []modEntry
	catStatus    string
	catStatusErr bool
	catBusy      bool
	scroll       float32
	scrollTarget float32

	// GitHub-обновления
	updMu        sync.Mutex
	updChecking  bool
	updStatus    string
	updErr       bool
	updAvail     bool
	playChecking bool
	updVersion   string
	updNotes     string
	updAssets    []ghAsset
	updating     bool
	updProgress  float32

	// вкладка «Обновления» (UPDATES.md из GitHub-репозитория)
	chMu           sync.Mutex
	chText         string
	chStatus       string
	chErr          bool
	chBusy         bool
	chLoaded       bool
	chSrc          string
	chLines        []string
	chLinesW       int32
	chLinesText    string
	chScroll       float32
	chScrollTarget float32

	zones []zone

	fontBrand uintptr
	fontHero  uintptr
	fontTitle uintptr
	fontSub   uintptr
	fontLabel uintptr
	fontValue uintptr
	fontBtn   uintptr
	fontBtnSm uintptr
	fontLog   uintptr
}

var currentUI *UI

// ---------- Win32 рисование ----------

func fillRect(hdc uintptr, x, y, w, h int32, color uint32) {
	if w <= 0 || h <= 0 {
		return
	}
	br, _, _ := pCreateSolidBrush.Call(uintptr(color))
	r := rect{x, y, x + w, y + h}
	pFillRect.Call(hdc, uintptr(unsafe.Pointer(&r)), br)
	pDeleteObject.Call(br)
}

func fillRound(hdc uintptr, x, y, w, h, radius int32, color uint32) {
	if w <= 0 || h <= 0 {
		return
	}
	br, _, _ := pCreateSolidBrush.Call(uintptr(color))
	pen, _, _ := pGetStockObject.Call(8) // NULL_PEN
	old, _, _ := pSelectObject.Call(hdc, pen)
	oldBr, _, _ := pSelectObject.Call(hdc, br)
	e := radius * 2
	pRoundRect.Call(hdc, uintptr(x), uintptr(y), uintptr(x+w), uintptr(y+h), uintptr(e), uintptr(e))
	pSelectObject.Call(hdc, old)
	pSelectObject.Call(hdc, oldBr)
	pDeleteObject.Call(br)
}

// roundCard рисует карточку: свечение + рамка + градиентная заливка.
func roundCard(hdc uintptr, r rect, radius int32, bord, top, bottom uint32) {
	fillRound(hdc, r.left, r.top, r.right-r.left, r.bottom-r.top, radius, bord)
	fillRound(hdc, r.left+1, r.top+1, r.right-r.left-2, r.bottom-r.top-2, radius-1, top)
	// лёгкий вертикальный градиент внутри (нижняя половина чуть темнее)
	inner := rect{r.left + 1, r.top + 1, r.right - 1, r.bottom - 1}
	if inner.bottom-inner.top > 8 && inner.right-inner.left > 8 {
		if top != bottom {
			gradFill(hdc, inner.left+1, inner.top+(inner.bottom-inner.top)/2, inner.right-inner.left-2,
				(inner.bottom-inner.top)/2-1, top, bottom, true)
		}
	}
}

func drawText(hdc uintptr, text string, x, y, w, h int32, font uintptr, color uint32, flags uint32) {
	if text == "" {
		return
	}
	old, _, _ := pSelectObject.Call(hdc, font)
	pSetTextColor.Call(hdc, uintptr(color))
	pSetBkMode.Call(hdc, 1) // TRANSPARENT
	t, _ := syscall.UTF16PtrFromString(text)
	r := rect{x, y, x + w, y + h}
	pDrawTextW.Call(hdc, uintptr(unsafe.Pointer(t)), ^uintptr(0), uintptr(unsafe.Pointer(&r)), uintptr(flags))
	pSelectObject.Call(hdc, old)
}

func textWidth(hdc uintptr, text string, font uintptr) int32 {
	if text == "" {
		return 0
	}
	old, _, _ := pSelectObject.Call(hdc, font)
	t, _ := syscall.UTF16PtrFromString(text)
	var sz struct{ cx, cy int32 }
	pGetTextExtentPoint32W.Call(hdc, uintptr(unsafe.Pointer(t)), uintptr(len([]rune(text))), uintptr(unsafe.Pointer(&sz)))
	pSelectObject.Call(hdc, old)
	return sz.cx
}

// trimToWidth обрезает строку под ширину с многоточием.
func trimToWidth(hdc uintptr, text string, font uintptr, maxW int32) string {
	if textWidth(hdc, text, font) <= maxW {
		return text
	}
	r := []rune(text)
	for len(r) > 1 && textWidth(hdc, string(r)+"…", font) > maxW {
		r = r[:len(r)-1]
	}
	return string(r) + "…"
}

type trivertex struct{ x, y, r, g, b, a uint16 }
type gradRect struct{ ul, lr uint32 }

// gradFill — градиентная заливка (vertical=true — сверху вниз, иначе слева направо).
func gradFill(hdc uintptr, x, y, w, h int32, c1, c2 uint32, vertical bool) {
	if w <= 0 || h <= 0 {
		return
	}
	var v [2]trivertex
	v[0] = trivertex{uint16(x), uint16(y), uint16((c1 & 0xFF) << 8), uint16(((c1 >> 8) & 0xFF) << 8), uint16(((c1 >> 16) & 0xFF) << 8), 0}
	v[1] = trivertex{uint16(x + w), uint16(y + h), uint16((c2 & 0xFF) << 8), uint16(((c2 >> 8) & 0xFF) << 8), uint16(((c2 >> 16) & 0xFF) << 8), 0}
	gr := gradRect{0, 1}
	mode := uintptr(1) // GRADIENT_FILL_RECT_H
	if vertical {
		mode = 0 // GRADIENT_FILL_RECT_V
	}
	pGradientFill.Call(hdc, uintptr(unsafe.Pointer(&v)), 2, uintptr(unsafe.Pointer(&gr)), 1, mode)
}

// alphaRect — полупрозрачный прямоугольник (1x1 DIB + AlphaBlend с SourceConstantAlpha).
func alphaRect(hdc uintptr, x, y, w, h int32, color uint32, alpha uint8) {
	initSolid()
	if solidDC == 0 || alpha == 0 || w <= 0 || h <= 0 {
		return
	}
	px := unsafe.Slice((*byte)(unsafe.Pointer(solidBits)), 4)
	px[0] = byte((color >> 16) & 0xFF)
	px[1] = byte((color >> 8) & 0xFF)
	px[2] = byte(color & 0xFF)
	px[3] = 255
	bf := uintptr(alpha)<<16 | 0
	pAlphaBlend.Call(hdc, uintptr(x), uintptr(y), uintptr(w), uintptr(h), solidDC, 0, 0, 1, 1, bf)
}

func alphaRound(hdc uintptr, x, y, w, h, radius int32, color uint32, alpha uint8) {
	if alpha == 0 || w <= 0 || h <= 0 {
		return
	}
	// маска скруглённой формы через DIB-битмап с альфой цвета
	key := uint64(color&0x00FFFFFF) | uint64(0x100000000)
	g := getShapeMask(hdc, w, h, radius, key)
	if g == nil {
		return
	}
	bf := uintptr(alpha)<<16 | 1<<24
	pAlphaBlend.Call(hdc, uintptr(x), uintptr(y), uintptr(w), uintptr(h), g.dc, 0, 0, uintptr(g.tw), uintptr(g.th), bf)
}

// ---------- Анимации ----------

func (u *UI) anim(id string, target float32) float32 {
	v := u.anims[id]
	k := 1 - float32(math.Exp(-float64(u.dt)*15))
	v += (target - v) * k
	if math.Abs(float64(target-v)) < 0.002 {
		v = target
	} else {
		u.animTick = u.tick
	}
	u.anims[id] = v
	return v
}

func (u *UI) easeTrans() float32 {
	t := u.trans
	if t < 0 {
		t = 0
	}
	if t > 1 {
		t = 1
	}
	return 1 - (1-t)*(1-t)*(1-t)
}

// ---------- Запуск окна ----------

func runUI(cfg *Config, eng *Engine) {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()

	pSetProcessDPIAware.Call()
	u := &UI{
		cfg: cfg, eng: eng, ramMB: cfg.RAMMB,
		nick: []rune(cfg.Nickname), repoBuf: []rune(cfg.Repo),
		anims: map[string]float32{}, lastTick: time.Now(),
	}
	if lic, err := loadStoredLicense(); err == nil {
		u.licensed = true
		u.licenseExp = lic.Expires
		u.licenseID = lic.ID
		u.licenseRole = normalizeRole(lic.Role)
	} else {
		u.screen = scrActivation
	}
	u.createFonts()
	currentUI = u

	hInst, _, _ := pGetModuleHandleW.Call(0)
	className, _ := syscall.UTF16PtrFromString("MukhosranskClientWnd")
	title, _ := syscall.UTF16PtrFromString(appNameCyr + " — " + appNameEn)

	style := uint32(wsOverlapped | wsCaption | wsSysMenu | wsMinimizeBox | wsMaximizeBox | wsThickFrame)
	exStyle := uint32(wsExAppWindow)
	loadAppIcons()
	wc := wndClassEx{
		cbSize:        uint32(unsafe.Sizeof(wndClassEx{})),
		lpfnWndProc:   syscall.NewCallback(wndProc),
		hInstance:     hInst,
		hIcon:         iconBig,
		hCursor:       0,
		lpszClassName: className,
		hIconSm:       iconSm,
	}
	if r, _, _ := pRegisterClassExW.Call(uintptr(unsafe.Pointer(&wc))); r == 0 {
		showFatal("Не удалось зарегистрировать окно лаунчера")
		return
	}
	wr := rect{0, 0, clientW, clientH}
	pAdjustWindowRectEx.Call(uintptr(unsafe.Pointer(&wr)), uintptr(style), 0, uintptr(exStyle))
	ww := int32(wr.right - wr.left)
	wh := int32(wr.bottom - wr.top)
	sw, _, _ := pGetSystemMetrics.Call(0)
	sh, _, _ := pGetSystemMetrics.Call(1)

	hwnd, _, _ := pCreateWindowExW.Call(
		uintptr(exStyle), uintptr(unsafe.Pointer(className)), uintptr(unsafe.Pointer(title)),
		uintptr(style|wsVisible), uintptr((int32(sw)-ww)/2), uintptr((int32(sh)-wh)/2), uintptr(ww), uintptr(wh),
		0, 0, hInst, 0)
	if hwnd == 0 {
		showFatal("Не удалось создать окно лаунчера")
		return
	}
	u.hwnd = hwnd
	u.measure()
	pShowWindow.Call(hwnd, swShowMaximized)
	if u.isAdmin() {
		u.setFullscreen()
		u.goTo(scrAdmin)
	}
	pUpdateWindow.Call(hwnd)
	pSetTimer.Call(hwnd, 1, 33, 0)
	if strings.TrimSpace(cfg.Repo) != "" {
		go u.startUpdateCheck(true)
	}

	var m msg
	for {
		r, _, _ := pGetMessageW.Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
		if int32(r) <= 0 {
			break
		}
		pTranslateMessage.Call(uintptr(unsafe.Pointer(&m)))
		pDispatchMessageW.Call(uintptr(unsafe.Pointer(&m)))
	}
	u.deleteFonts()
}

func (u *UI) measure() {
	var r rect
	if u.hwnd != 0 {
		pGetClientRect.Call(u.hwnd, uintptr(unsafe.Pointer(&r)))
	}
	if r.right > 0 && r.bottom > 0 {
		u.w, u.h = r.right-r.left, r.bottom-r.top
	} else if u.w == 0 {
		u.w, u.h = clientW, clientH
	}
}

func (u *UI) createFonts() {
	mk := func(height int32, weight int32, face string) uintptr {
		f, _ := syscall.UTF16PtrFromString(face)
		h, _, _ := pCreateFontW.Call(
			uintptr(-height), 0, 0, 0, uintptr(weight), 0, 0, 0, 1, 0, 0, 5, 0, uintptr(unsafe.Pointer(f)))
		return h
	}
	u.fontBrand = mk(26, 800, "Segoe UI")
	u.fontHero = mk(22, 700, "Segoe UI")
	u.fontTitle = mk(17, 700, "Segoe UI")
	u.fontSub = mk(12, 400, "Segoe UI")
	u.fontLabel = mk(11, 700, "Segoe UI")
	u.fontValue = mk(15, 600, "Segoe UI")
	u.fontBtn = mk(20, 800, "Segoe UI")
	u.fontBtnSm = mk(13, 600, "Segoe UI")
	u.fontLog = mk(12, 400, "Consolas")
}

func (u *UI) deleteFonts() {
	for _, f := range []uintptr{u.fontBrand, u.fontHero, u.fontTitle, u.fontSub, u.fontLabel, u.fontValue, u.fontBtn, u.fontBtnSm, u.fontLog} {
		if f != 0 {
			pDeleteObject.Call(f)
		}
	}
}

// ---------- Буфер обмена и клавиши ----------

func ctrlPressed() bool {
	r, _, _ := pGetKeyState.Call(vkCtrl)
	return int16(r) < 0
}

func setClipboardText(text string) bool {
	if text == "" {
		return false
	}
	if r, _, _ := pOpenClipboard.Call(0); r == 0 {
		return false
	}
	defer pCloseClipboard.Call()
	pEmptyClipboard.Call()
	u16, err := syscall.UTF16FromString(text)
	if err != nil {
		return false
	}
	size := uintptr(len(u16) * 2)
	h, _, _ := pGlobalAlloc.Call(0x0042, size) // GMEM_MOVEABLE | GMEM_ZEROINIT
	if h == 0 {
		return false
	}
	ptr, _, _ := pGlobalLock.Call(h)
	if ptr == 0 {
		return false
	}
	for i, v := range u16 {
		*(*uint16)(unsafe.Pointer(ptr + uintptr(i)*2)) = v
	}
	pGlobalUnlock.Call(h)
	if r, _, _ := pSetClipboardData.Call(cfUnicode, h); r == 0 {
		return false
	}
	return true
}

func clipboardText() string {
	if r, _, _ := pOpenClipboard.Call(0); r == 0 {
		return ""
	}
	defer pCloseClipboard.Call()
	h, _, _ := pGetClipboardData.Call(cfUnicode)
	if h == 0 {
		return ""
	}
	p, _, _ := pGlobalLock.Call(h)
	if p == 0 {
		return ""
	}
	defer pGlobalUnlock.Call(h)
	var buf []uint16
	for i := uintptr(0); i < 1<<16; i++ {
		v := *(*uint16)(unsafe.Pointer(p + i*2))
		if v == 0 {
			break
		}
		buf = append(buf, v)
	}
	return syscall.UTF16ToString(buf)
}

// ---------- Обработка окна ----------

func wndProc(hwnd uintptr, message uintptr, wParam, lParam uintptr) uintptr {
	u := currentUI
	if u == nil {
		r, _, _ := pDefWindowProcW.Call(hwnd, message, wParam, lParam)
		return r
	}
	switch uint32(message) {
	case wmEraseBkg:
		return 1
	case wmSize:
		u.measure()
		pInvalidateRect.Call(hwnd, 0, 0)
		r, _, _ := pDefWindowProcW.Call(hwnd, message, wParam, lParam)
		return r
	case wmGetMinMaxInfo:
		if lParam != 0 {
			mm := (*minMaxInfo)(unsafe.Pointer(lParam))
			mm.minTrackSize = point{minW, minH}
		}
		return 0
	case wmPaint:
		u.onPaint(hwnd)
		return 0
	case wmTimer:
		u.onTimer(hwnd)
		return 0
	case wmKeyDone:
		u.applyKeyResult()
		pInvalidateRect.Call(hwnd, 0, 0)
		return 0
	case wmAdminDone, wmSupportDone:
		pInvalidateRect.Call(hwnd, 0, 0)
		return 0
	case wmMouseMove:
		u.mouseX = int32(int16(lParam & 0xFFFF))
		u.mouseY = int32(int16((lParam >> 16) & 0xFFFF))
		u.buildZones()
		u.hover = u.zoneAt(u.mouseX, u.mouseY).id
		if u.draggingRAM {
			if z := u.findZone("ram"); z != nil {
				u.setRAMFromX(u.mouseX, z.r)
			}
		}
		return 0
	case wmLButtonDown:
		u.mouseX = int32(int16(lParam & 0xFFFF))
		u.mouseY = int32(int16((lParam >> 16) & 0xFFFF))
		u.buildZones()
		u.onClick(u.zoneAt(u.mouseX, u.mouseY))
		pInvalidateRect.Call(hwnd, 0, 0)
		return 0
	case wmLButtonUp:
		u.draggingRAM = false
		u.cfg.RAMMB = u.ramMB
		return 0
	case wmMouseWheel:
		if u.screen == scrMods {
			delta := int16((wParam >> 16) & 0xFFFF)
			u.scrollTarget -= float32(delta) / 120 * 120
			u.clampScroll()
		} else if u.screen == scrUpdates {
			delta := int16((wParam >> 16) & 0xFFFF)
			u.chScrollTarget -= float32(delta) / 120 * 80
			u.clampUpdatesScroll()
		} else if u.screen == scrAdmin {
			delta := int16((wParam >> 16) & 0xFFFF)
			u.adminScrollTo -= float32(delta) / 120 * 90
			u.clampAdminScroll()
		} else if u.screen == scrSupport {
			delta := int16((wParam >> 16) & 0xFFFF)
			u.supportScrollTo -= float32(delta) / 120 * 70
			u.clampSupportScroll()
		}
		return 0
	case wmKeyDown:
		if wParam == vkV && ctrlPressed() {
			switch {
			case u.screen == scrActivation:
				u.pasteKey()
			case u.screen == scrMods:
				u.pasteCatalogQuery()
			case u.screen == scrSupport && u.focus == "support":
				u.pasteSupportInput()
			case u.focus == "admexp":
				u.pasteAdminExp()
			case u.focus == "repo":
				u.pasteRepo()
			}
			pInvalidateRect.Call(hwnd, 0, 0)
			return 0
		}
		if wParam == vkReturn {
			switch {
			case u.screen == scrActivation:
				u.doActivate()
			case u.screen == scrMods:
				u.startCatalogSearch()
			case u.screen == scrAdmin && u.focus == "admexp":
				u.adminCreateKey()
			case u.screen == scrSupport:
				u.sendSupportCurrent()
			case u.screen == scrSettings && u.focus == "repo":
				u.applyRepoAndCheck()
			}
			pInvalidateRect.Call(hwnd, 0, 0)
			return 0
		}
		if wParam == vkEscape {
			if u.screen != scrActivation && u.screen != scrMain {
				u.goTo(scrMain)
				pInvalidateRect.Call(hwnd, 0, 0)
			}
			return 0
		}
	case wmChar:
		ch := rune(wParam)
		switch u.screen {
		case scrActivation:
			if ch == vkBack {
				if len(u.keyInput) > 0 {
					u.keyInput = u.keyInput[:len(u.keyInput)-1]
				}
			} else if ch >= 33 && ch <= 126 && len(u.keyInput) < 400 {
				u.keyInput = append(u.keyInput, ch)
			}
		case scrMods:
			if ch == vkBack {
				if len(u.catSearch) > 0 {
					u.catSearch = u.catSearch[:len(u.catSearch)-1]
				}
			} else if len(u.catSearch) < 300 && (ch == ' ' || (ch >= 33 && ch <= 126) || (ch >= 0x0400 && ch <= 0x04FF)) {
				u.catSearch = append(u.catSearch, ch)
			}
		case scrAdmin:
			if u.focus == "admexp" {
				if ch == vkBack {
					if len(u.adminExp) > 0 {
						u.adminExp = u.adminExp[:len(u.adminExp)-1]
					}
				} else if len(u.adminExp) < 40 && ch > 32 && ch <= 126 {
					u.adminExp = append(u.adminExp, ch)
				}
			}
		case scrSupport:
			if u.focus == "support" {
				if ch == vkBack {
					if len(u.supportInput) > 0 {
						u.supportInput = u.supportInput[:len(u.supportInput)-1]
					}
				} else if len(u.supportInput) < 1000 && (ch >= 32 && ch <= 126 || ch >= 0x0400 && ch <= 0x04FF || ch == '№' || ch == '«' || ch == '»' || ch == '—' || ch == '…') {
					u.supportInput = append(u.supportInput, ch)
				}
			}
		default:
			if u.focus == "nick" {
				if ch == vkBack {
					if len(u.nick) > 0 {
						u.nick = u.nick[:len(u.nick)-1]
					}
				} else if len(u.nick) < 16 && ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9') || ch == '_') {
					u.nick = append(u.nick, ch)
				}
			} else if u.focus == "repo" {
				if ch == vkBack {
					if len(u.repoBuf) > 0 {
						u.repoBuf = u.repoBuf[:len(u.repoBuf)-1]
					}
				} else if len(u.repoBuf) < 100 && ch > 32 && ch <= 126 {
					u.repoBuf = append(u.repoBuf, ch)
				}
			}
		}
		pInvalidateRect.Call(hwnd, 0, 0)
		return 0
	case wmSetCursor:
		if u.hover != "" {
			h, _, _ := pLoadCursorW.Call(0, idcHand)
			pSetCursor.Call(h)
			return 1
		}
		return 0
	case wmClose:
		u.saveSettings()
		pPostQuitMessage.Call(0)
		return 0
	case wmDestroy:
		pPostQuitMessage.Call(0)
		return 0
	}
	r, _, _ := pDefWindowProcW.Call(hwnd, message, wParam, lParam)
	return r
}

func (u *UI) onTimer(hwnd uintptr) {
	now := time.Now()
	dt := float32(now.Sub(u.lastTick).Seconds())
	if dt > 0.12 {
		dt = 0.12
	}
	u.lastTick = now
	u.dt = dt
	u.timeSec += float64(dt)
	if u.trans < 1 {
		u.trans += dt * 4.5
		if u.trans > 1 {
			u.trans = 1
		}
	}
	// плавная прокрутка каталога, обновлений, админ-панели и поддержки
	if u.screen == scrMods || u.screen == scrUpdates || u.screen == scrAdmin || u.screen == scrSupport {
		var cur, tgt *float32
		switch u.screen {
		case scrMods:
			cur, tgt = &u.scroll, &u.scrollTarget
		case scrUpdates:
			cur, tgt = &u.chScroll, &u.chScrollTarget
		case scrAdmin:
			cur, tgt = &u.adminScroll, &u.adminScrollTo
		default:
			cur, tgt = &u.supportScroll, &u.supportScrollTo
		}
		if math.Abs(float64(*tgt-*cur)) > 0.5 {
			k := 1 - float32(math.Exp(-float64(dt)*14))
			*cur += (*tgt - *cur) * k
		} else {
			*cur = *tgt
		}
	}
	if u.screen == scrSupport {
		u.maybePollSupport()
	}
	u.tick++
	// Перерисовываем каждый тик только когда что-то движется; в покое — реже,
	// чтобы не грузить процессор и не подтормаживать.
	active := u.trans < 1 || u.hover != u.lastHover || u.animTick >= u.tick-1 ||
		u.scroll != u.scrollTarget || u.chScroll != u.chScrollTarget || u.focus != "" || u.busyNow() ||
		u.adminScroll != u.adminScrollTo || u.supportScroll != u.supportScrollTo
	if active || u.tick%5 == 0 {
		pInvalidateRect.Call(hwnd, 0, 0)
	}
	u.lastHover = u.hover
}

func (u *UI) busyNow() bool {
	if running, _, _, _ := u.eng.status(); running {
		return true
	}
	u.catMu.Lock()
	cb := u.catBusy
	u.catMu.Unlock()
	if cb {
		return true
	}
	u.updMu.Lock()
	ub := u.updChecking || u.updating
	u.updMu.Unlock()
	if ub {
		return true
	}
	u.chMu.Lock()
	chb := u.chBusy
	u.chMu.Unlock()
	if chb {
		return true
	}
	u.keyMu.Lock()
	kb := u.keyBusy
	u.keyMu.Unlock()
	if kb {
		return true
	}
	u.adminMu.Lock()
	ab := u.adminBusy
	u.adminMu.Unlock()
	if ab {
		return true
	}
	u.supportMu.Lock()
	sb := u.supportBusy
	u.supportMu.Unlock()
	return sb
}

func (u *UI) goTo(screen int) {
	if u.screen == screen {
		return
	}
	u.screen = screen
	u.trans = 0
	u.focus = ""
	if screen == scrMods {
		u.focus = "cat"
		u.buildZones()
	}
	if screen == scrUpdates {
		u.chScroll = 0
		u.chScrollTarget = 0
		u.startUpdatesFetch(false)
	}
	if screen == scrAdmin {
		u.adminScroll, u.adminScrollTo = 0, 0
		u.startAdminLoad()
	}
	if screen == scrSupport {
		u.supportScroll, u.supportScrollTo = 0, 0
		u.enterSupport()
	}
	u.buildZones()
}

func (u *UI) onClick(z zone) {
	switch z.id {
	case "":
		if u.screen == scrMain || u.screen == scrSettings {
			u.focus = ""
		}
		return
	case "telegram":
		_ = exec.Command("rundll32", "url.dll,FileProtocolHandler", "https://t.me/KillerKC2").Start()
	case "navMain":
		u.saveSettings()
		u.goTo(scrMain)
	case "navMods":
		u.saveSettings()
		u.goTo(scrMods)
		if !u.catalogHasData() {
			u.startCatalogTop()
		}
	case "navSettings":
		u.saveSettings()
		u.goTo(scrSettings)
	case "navUpdates":
		u.saveSettings()
		u.goTo(scrUpdates)
	case "navAdmin":
		u.saveSettings()
		u.goTo(scrAdmin)
	case "navSupport":
		u.saveSettings()
		u.goTo(scrSupport)
	case "updRefresh":
		u.startUpdatesFetch(true)
	case "licensePill":
		u.goTo(scrSettings)
	case "updateBanner":
		u.startUpdateApply()
	case "nick":
		u.focus = "nick"
	case "repoField":
		u.focus = "repo"
	case "ram":
		u.draggingRAM = true
		u.setRAMFromX(u.mouseX, z.r)
	case "play":
		u.onPlay()
	case "playNoClient":
		u.onPlayNoClient()
	case "stopGame":
		u.eng.Cancel()
	case "activate":
		u.doActivate()
	case "paste":
		u.pasteKey()
	case "unlink":
		u.doUnlink()
	case "skinPick":
		u.pickAndApplySkin()
	case "skinClear":
		u.clearLauncherSkin()
	case "skinFolder":
		u.openDir(filepath.Join(u.cfg.GameDir, "config", "mukhosransk", "skins"))
	case "gamedir":
		u.openDir(u.cfg.GameDir)
	case "modsdir":
		u.openDir(u.cfg.modsDir())
	case "checkUpd":
		u.applyRepoAndCheck()
	case "applyUpd":
		u.startUpdateApply()
	case "catSearchBtn":
		u.startCatalogSearch()
	case "catRefBtn":
		u.startCatalogRef()
	case "catTopBtn":
		u.startCatalogTop()
	case "catSrcMod":
		u.setCatalogSource(sourceModrinth)
	case "catSrcCf":
		u.setCatalogSource(sourceCurseForge)
	default:
		if u.handleAdminZone(z.id) {
			return
		}
		if u.handleSupportZone(z.id) {
			return
		}
		if strings.HasPrefix(z.id, "mod:") {
			if idx, err := strconv.Atoi(strings.TrimPrefix(z.id, "mod:")); err == nil {
				u.catalogInstall(idx)
			}
		}
	}
}

func (u *UI) findZone(id string) *zone {
	for i := range u.zones {
		if u.zones[i].id == id {
			return &u.zones[i]
		}
	}
	return nil
}

func (ui *UI) zoneAt(x, y int32) zone {
	for _, z := range ui.zones {
		if x >= z.r.left && x <= z.r.right && y >= z.r.top && y <= z.r.bottom {
			return z
		}
	}
	return zone{}
}

func (u *UI) setRAMFromX(x int32, r rect) {
	f := float64(x-r.left) / float64(max(int(r.right-r.left), 1))
	if f < 0 {
		f = 0
	}
	if f > 1 {
		f = 1
	}
	ram := minRAM + int(f*float64(maxRAM-minRAM))
	ram = (ram + 128) / 256 * 256
	if ram < minRAM {
		ram = minRAM
	}
	if ram > maxRAM {
		ram = maxRAM
	}
	u.ramMB = ram
}

func (u *UI) pasteKey() {
	text := strings.TrimSpace(clipboardText())
	if text == "" {
		u.keyMsg = "Буфер обмена пуст"
		u.keyMsgErr = true
		return
	}
	var out []rune
	for _, r := range text {
		if (r >= 33 && r <= 126) || r == '-' || r == '_' {
			out = append(out, r)
		}
	}
	if len(out) > 400 {
		out = out[:400]
	}
	u.keyInput = out
	u.keyMsg = ""
	u.keyMsgErr = false
	u.doActivate()
}

func (u *UI) doActivate() {
	key := strings.TrimSpace(string(u.keyInput))
	if key == "" {
		u.keyMsg = "Введите ключ активации"
		u.keyMsgErr = true
		return
	}
	u.keyMu.Lock()
	if u.keyBusy {
		u.keyMu.Unlock()
		return
	}
	u.keyBusy = true
	u.keyResult = nil
	u.keyResErr = ""
	u.keyMu.Unlock()
	u.keyMsg = "Проверяю ключ..."
	u.keyMsgErr = false
	go func(k string) {
		lic, err := activateKey(k)
		u.keyMu.Lock()
		u.keyBusy = false
		if err != nil {
			u.keyResErr = err.Error()
			u.keyResult = nil
		} else {
			u.keyResErr = ""
			u.keyResult = lic
		}
		u.keyMu.Unlock()
		if u.hwnd != 0 {
			pPostMessageW.Call(u.hwnd, wmKeyDone, 0, 0)
		}
	}(key)
}

// applyKeyResult применяет результат проверки ключа в UI-потоке.
func (u *UI) applyKeyResult() {
	u.keyMu.Lock()
	lic, errText := u.keyResult, u.keyResErr
	u.keyMu.Unlock()
	if errText != "" {
		u.keyMsg = "Ключ отклонён: " + errText
		u.keyMsgErr = true
		return
	}
	if lic == nil {
		return
	}
	u.licensed = true
	u.licenseExp = lic.Expires
	u.licenseID = lic.ID
	u.licenseRole = normalizeRole(lic.Role)
	u.keyMsg = ""
	u.keyInput = nil
	u.keyMsgErr = false
	if u.isAdmin() {
		u.setFullscreen()
		u.goTo(scrAdmin)
		return
	}
	u.goTo(scrMain)
}

func (u *UI) doUnlink() {
	if err := removeLicense(); err != nil {
		u.licMsg = err.Error()
		return
	}
	u.licMsg = ""
	u.licensed = false
	u.licenseExp = time.Time{}
	u.licenseID = ""
	u.licenseRole = ""
	u.keyInput = nil
	u.keyMsg = "Ключ отвязан. Введите новый ключ активации."
	u.keyMsgErr = false
	u.goTo(scrActivation)
}

func (u *UI) preparePlay() bool {
	if !u.licensed || u.licenseExp.IsZero() || time.Now().After(u.licenseExp) {
		u.licensed = false
		u.goTo(scrActivation)
		u.keyMsg = "Лицензия не активна или срок действия истёк — введите ключ"
		u.keyMsgErr = true
		return false
	}
	nick := strings.TrimSpace(string(u.nick))
	if nick == "" {
		u.focus = "nick"
		return false
	}
	u.cfg.Nickname = nick
	u.cfg.RAMMB = u.ramMB
	_ = u.cfg.save()
	return true
}

func (u *UI) onPlay() {
	if !u.preparePlay() {
		return
	}
	go u.syncSkinOnPlay(strings.TrimSpace(u.cfg.Nickname))
	u.preflightClientPlay()
}

func (u *UI) onPlayNoClient() {
	if !u.preparePlay() {
		return
	}
	u.eng.logf("Запуск Minecraft без визуального клиента (ванильный режим).")
	u.eng.PlayMode(false)
}

// preflightClientPlay: для игры с визуальным клиентом проверяем обновление.
// Если вышла новая версия — принудительно обновляем лаунчер и клиент.
func (u *UI) preflightClientPlay() {
	u.updMu.Lock()
	if u.playChecking || u.updating {
		u.updMu.Unlock()
		return
	}
	u.playChecking = true
	u.updMu.Unlock()
	u.eng.setStage("Проверка обновлений...", 0.01)
	go func() {
		defer func() {
			u.updMu.Lock()
			u.playChecking = false
			u.updMu.Unlock()
		}()
		repo := normalizeRepo(string(u.repoBuf))
		if repo == "" {
			repo = normalizeRepo(u.cfg.Repo)
		}
		if repo == "" {
			repo = defaultRepo
		}
		rel, err := fetchLatestRelease(repo)
		if err != nil {
			u.eng.logf("Не удалось проверить обновления: %v — запускаю с текущей версией клиента.", err)
			u.eng.PlayMode(true)
			return
		}
		latest := strings.TrimPrefix(strings.TrimPrefix(rel.TagName, "v"), "V")
		if isNewerVersion(latest, launcherVersion) {
			u.updMu.Lock()
			u.updVersion = latest
			u.updNotes = rel.Body
			u.updAssets = append([]ghAsset(nil), rel.Assets...)
			u.updAvail = true
			u.updErr = false
			u.updStatus = "Вышло обновление v" + latest + " — для игры с визуальным клиентом нужно обновиться"
			u.updMu.Unlock()
			u.eng.logf("Вышло обновление v%s. Для игры с визуальным клиентом требуется обновление — запускаю обновление лаунчера и клиента.", latest)
			u.eng.setStage("Требуется обновление v"+latest+" — обновляю лаунчер и клиент...", 0.1)
			u.startUpdateApply()
			return
		}
		u.updAvail = false
		u.updVersion = latest
		u.updMu.Lock()
		u.updStatus = "Установлена последняя версия (v" + launcherVersion + ")"
		u.updErr = false
		u.updMu.Unlock()
		u.eng.PlayMode(true)
	}()
}

func (u *UI) openDir(dir string) {
	_ = os.MkdirAll(dir, 0o755)
	_ = exec.Command("explorer.exe", dir).Start()
}

func (u *UI) saveSettings() {
	nick := strings.TrimSpace(string(u.nick))
	if nick == "" {
		nick = "Player"
	}
	u.cfg.Nickname = nick
	u.cfg.RAMMB = u.ramMB
	repo := strings.TrimSpace(string(u.repoBuf))
	repo = strings.TrimPrefix(repo, "https://github.com/")
	repo = strings.TrimSuffix(repo, "/")
	if repo == "" {
		repo = defaultRepo
	}
	u.cfg.Repo = repo
	_ = u.cfg.save()
}

func (u *UI) onPaint(hwnd uintptr) {
	var ps paintStruct
	hdc, _, _ := pBeginPaint.Call(hwnd, uintptr(unsafe.Pointer(&ps)))
	var cr rect
	pGetClientRect.Call(hwnd, uintptr(unsafe.Pointer(&cr)))
	w, h := cr.right-cr.left, cr.bottom-cr.top
	if w <= 0 || h <= 0 {
		pEndPaint.Call(hwnd, uintptr(unsafe.Pointer(&ps)))
		return
	}
	u.w, u.h = w, h
	u.ensureBuffers(hdc, w, h)
	u.draw(u.bufDC, w, h)
	pBitBlt.Call(hdc, 0, 0, uintptr(w), uintptr(h), u.bufDC, 0, 0, 0x00CC0020)
	pEndPaint.Call(hwnd, uintptr(unsafe.Pointer(&ps)))
}

// ensureBuffers держит постоянный задний буфер и кэш статичного фона.
// Пересоздаются только при изменении размера окна.
func (u *UI) ensureBuffers(hdc uintptr, w, h int32) {
	if u.bufDC == 0 || u.bufW != w || u.bufH != h {
		if u.bufBmp != 0 {
			pDeleteObject.Call(u.bufBmp)
		}
		if u.bufDC != 0 {
			pDeleteDC.Call(u.bufDC)
		}
		u.bufDC, _, _ = pCreateCompatibleDC.Call(hdc)
		u.bufBmp, _, _ = pCreateCompatibleBitmap.Call(hdc, uintptr(w), uintptr(h))
		pSelectObject.Call(u.bufDC, u.bufBmp)
		u.bufW, u.bufH = w, h
	}
	if u.bgDC == 0 || u.bgW != w || u.bgH != h {
		if u.bgBmp != 0 {
			pDeleteObject.Call(u.bgBmp)
		}
		if u.bgDC != 0 {
			pDeleteDC.Call(u.bgDC)
		}
		u.bgDC, _, _ = pCreateCompatibleDC.Call(hdc)
		u.bgBmp, _, _ = pCreateCompatibleBitmap.Call(hdc, uintptr(w), uintptr(h))
		pSelectObject.Call(u.bgDC, u.bgBmp)
		u.bgW, u.bgH = w, h
		u.renderBackgroundCache(u.bgDC, w, h)
	}
}

func showFatal(text string) {
	msgBox := user32.NewProc("MessageBoxW")
	t, _ := syscall.UTF16PtrFromString(text)
	c, _ := syscall.UTF16PtrFromString(appNameCyr + " — " + appNameEn)
	msgBox.Call(0, uintptr(unsafe.Pointer(t)), uintptr(unsafe.Pointer(c)), 0x10)
}

var _ = fmt.Sprintf
var _ = runtime.GOOS
