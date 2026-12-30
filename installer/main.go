// Установщик «Мухосранск лаунчер» (Mukhosransk Launcher).
// Обычный мастер: поле пути установки (по умолчанию %LOCALAPPDATA%\Programs\Mukhosransk Launcher),
// кнопка «Обзор…» с выбором папки, галочки ярлыков и запуска, кнопка «УСТАНОВИТЬ».
// Режимы: /S (тихая установка, можно /D=путь), /uninstall (или имя exe содержит uninstall) — удаление.
package main

import (
	_ "embed"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"syscall"
	"unsafe"
)

//go:embed payload/MukhosranskLauncher.exe
var launcherExe []byte

const (
	setupClass = "MukhosranskSetupWnd"
	setupTitle = "Мухосранск лаунчер — установка"
	appName    = "Mukhosransk Launcher"
	appNameCyr = "Мухосранск лаунчер"
	appDirName = "Mukhosransk Launcher"
	appVer     = "2.3.7"
)

var (
	user32   = syscall.NewLazyDLL("user32.dll")
	gdi32    = syscall.NewLazyDLL("gdi32.dll")
	kernel32 = syscall.NewLazyDLL("kernel32.dll")
	shell32  = syscall.NewLazyDLL("shell32.dll")
	ole32    = syscall.NewLazyDLL("ole32.dll")

	pRegisterClassExW     = user32.NewProc("RegisterClassExW")
	pCreateWindowExW      = user32.NewProc("CreateWindowExW")
	pShowWindow           = user32.NewProc("ShowWindow")
	pUpdateWindow         = user32.NewProc("UpdateWindow")
	pGetMessageW          = user32.NewProc("GetMessageW")
	pTranslateMessage     = user32.NewProc("TranslateMessage")
	pDispatchMessageW     = user32.NewProc("DispatchMessageW")
	pDefWindowProcW       = user32.NewProc("DefWindowProcW")
	pPostQuitMessage      = user32.NewProc("PostQuitMessage")
	pPostMessageW         = user32.NewProc("PostMessageW")
	pSendMessageW         = user32.NewProc("SendMessageW")
	pDestroyWindow        = user32.NewProc("DestroyWindow")
	pSetFocus             = user32.NewProc("SetFocus")
	pGetWindowTextW       = user32.NewProc("GetWindowTextW")
	pSetWindowTextW       = user32.NewProc("SetWindowTextW")
	pBeginPaint           = user32.NewProc("BeginPaint")
	pEndPaint             = user32.NewProc("EndPaint")
	pGetClientRect        = user32.NewProc("GetClientRect")
	pInvalidateRect       = user32.NewProc("InvalidateRect")
	pFillRect             = user32.NewProc("FillRect")
	pDrawTextW            = user32.NewProc("DrawTextW")
	pMessageBoxW          = user32.NewProc("MessageBoxW")
	pSetTextColor         = gdi32.NewProc("SetTextColor")
	pSetBkMode            = gdi32.NewProc("SetBkMode")
	pLoadCursorW          = user32.NewProc("LoadCursorW")
	pSetCursor            = user32.NewProc("SetCursor")
	pGetModuleHandleW     = kernel32.NewProc("GetModuleHandleW")
	pSetProcessDPIAware   = user32.NewProc("SetProcessDPIAware")
	pCreateFontW          = gdi32.NewProc("CreateFontW")
	pSelectObject         = gdi32.NewProc("SelectObject")
	pCreateSolidBrush     = gdi32.NewProc("CreateSolidBrush")
	pDeleteObject         = gdi32.NewProc("DeleteObject")
	pRoundRect            = gdi32.NewProc("RoundRect")
	pGetStockObject       = gdi32.NewProc("GetStockObject")
	pDeleteDC             = gdi32.NewProc("DeleteDC")
	pSetBkColor           = gdi32.NewProc("SetBkColor")
	pSHBrowseForFolderW   = shell32.NewProc("SHBrowseForFolderW")
	pSHGetPathFromIDListW = shell32.NewProc("SHGetPathFromIDListW")
	pCoTaskMemFree        = ole32.NewProc("CoTaskMemFree")
	pCoInitializeEx       = ole32.NewProc("CoInitializeEx")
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
type browseInfo struct {
	hwndOwner      uintptr
	pidlRoot       uintptr
	pszDisplayName *uint16
	lpszTitle      *uint16
	ulFlags        uint32
	lpfn           uintptr
	lParam         uintptr
	iImage         int32
}

const (
	cw, ch = 640, 420

	// поле пути и кнопка «Обзор…»
	ex, ey, ew, eh = 30, 122, 424, 36
	bx, by, bw, bh = 466, 122, 144, 36

	// галочки
	cbX    = 30
	cbY0   = 190
	cbStep = 32

	// главная кнопка
	mainW, mainH = 280, 52
	mainX, mainY = (cw - mainW) / 2, 340

	wmDestroy     = 0x0002
	wmPaint       = 0x000F
	wmClose       = 0x0010
	wmEraseBkg    = 0x0014
	wmSetCursor   = 0x0020
	wmMouseMove   = 0x0200
	wmLBDown      = 0x0201
	wmCtlColorEdit = 0x0133
	wmInstallDone = 0x8001

	wsOverlapped  = 0x00000000
	wsCaption     = 0x00C00000
	wsSysMenu     = 0x00080000
	wsMinimizeBox = 0x00020000
	wsVisible     = 0x10000000
	wsChild       = 0x40000000
	wsTabStop     = 0x00010000
	esAutoHScroll = 0x00000080

	dtCenter      = 0x00000001
	dtVCenter     = 0x00000004
	dtSingleLine  = 0x00000020
	dtEndEllipsis = 0x00008000
)

type installOpts struct {
	desktop   bool
	startMenu bool
	run       bool
}

var (
	gHwnd       uintptr
	gEdit       uintptr
	gStatus     string
	gStatusErr  bool
	gFonts      [4]uintptr
	gDone       bool
	gBusy       bool
	gHover      string
	gBrushEdit  uintptr
	gOpts       = installOpts{desktop: true, startMenu: true, run: true}
	gBrowseDir  []uint16
	gBrowseCB   uintptr
	gResErr     error
	gInstallDir string
)

func rgb(r, g, b uint32) uint32 { return r | g<<8 | b<<16 }

func defaultInstallDir() string {
	base := os.Getenv("LOCALAPPDATA")
	if base == "" {
		base = os.TempDir()
	}
	return filepath.Join(base, "Programs", appDirName)
}

func desktopDir() string {
	h, err := os.UserHomeDir()
	if err != nil {
		return ""
	}
	return filepath.Join(h, "Desktop")
}

func startMenuDir() string {
	a := os.Getenv("APPDATA")
	if a == "" {
		return ""
	}
	return filepath.Join(a, "Microsoft", "Windows", "Start Menu", "Programs")
}

func normInstallDir(s string) (string, error) {
	s = strings.TrimSpace(s)
	s = strings.Trim(s, `"`)
	if s == "" {
		return "", errors.New("укажите папку установки")
	}
	s = filepath.Clean(s)
	if len(s) < 3 || s[1] != ':' || (s[2] != '\\' && s[2] != '/') {
		return "", errors.New("укажите полный путь, например D:\\Games\\" + appDirName)
	}
	if strings.EqualFold(s, `C:\Windows`) || strings.HasPrefix(strings.ToLower(s), `c:\windows\`) {
		return "", errors.New("нельзя устанавливать в папку Windows")
	}
	return s, nil
}

func argInstallDir() string {
	for _, a := range os.Args[1:] {
		if len(a) > 3 && strings.EqualFold(a[:3], "/D=") {
			return strings.Trim(strings.TrimSpace(a[3:]), `"`)
		}
	}
	return ""
}

func psShortcut(lnk, target, workdir string) error {
	script := "$ws=New-Object -ComObject WScript.Shell;" +
		"$s=$ws.CreateShortcut('" + strings.ReplaceAll(lnk, "'", "''") + "');" +
		"$s.TargetPath='" + strings.ReplaceAll(target, "'", "''") + "';" +
		"$s.WorkingDirectory='" + strings.ReplaceAll(workdir, "'", "''") + "';" +
		"$s.IconLocation='" + strings.ReplaceAll(target, "'", "''") + ",0';" +
		"$s.Description='" + appName + "';" +
		"$s.Save()"
	c := exec.Command("powershell.exe", "-NoProfile", "-WindowStyle", "Hidden", "-Command", script)
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	return c.Run()
}

func regAdd(name, typ, value string) {
	c := exec.Command("reg.exe", "add", `HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\MukhosranskLauncher`,
		"/v", name, "/t", typ, "/d", value, "/f")
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	_ = c.Run()
}

func doInstall(dir string, opts installOpts) error {
	if err := os.MkdirAll(dir, 0o755); err != nil {
		return fmt.Errorf("нет доступа к папке «%s»: %v", dir, err)
	}
	exe := filepath.Join(dir, "MukhosranskLauncher.exe")
	if err := os.WriteFile(exe, launcherExe, 0o755); err != nil {
		return fmt.Errorf("не удалось записать лаунчер в «%s»: %v", dir, err)
	}
	uninst := filepath.Join(dir, "Uninstall.exe")
	if self, err := os.Executable(); err == nil {
		if data, err := os.ReadFile(self); err == nil {
			_ = os.WriteFile(uninst, data, 0o755)
		}
	}
	// убираем ярлыки, если пользователь снял галочку, и создаём выбранные
	if d := desktopDir(); d != "" {
		lnk := filepath.Join(d, appName+".lnk")
		if opts.desktop {
			_ = psShortcut(lnk, exe, dir)
		} else {
			_ = os.Remove(lnk)
		}
	}
	if s := startMenuDir(); s != "" {
		lnk := filepath.Join(s, appName+".lnk")
		if opts.startMenu {
			_ = psShortcut(lnk, exe, dir)
		} else {
			_ = os.Remove(lnk)
		}
	}
	regAdd("DisplayName", "REG_SZ", appNameCyr+" ("+appName+")")
	regAdd("DisplayVersion", "REG_SZ", appVer)
	regAdd("Publisher", "REG_SZ", appName)
	regAdd("InstallLocation", "REG_SZ", dir)
	regAdd("DisplayIcon", "REG_SZ", exe)
	regAdd("UninstallString", "REG_SZ", `"`+uninst+`"`)
	regAdd("NoModify", "REG_DWORD", "1")
	regAdd("NoRepair", "REG_DWORD", "1")
	return nil
}

func uninstallDir() string {
	if self, err := os.Executable(); err == nil {
		d := filepath.Dir(self)
		if strings.EqualFold(filepath.Base(d), appDirName) {
			return d
		}
	}
	return defaultInstallDir()
}

const appDataName = "MukhosranskClient"

func launcherDataDir() string {
	a := os.Getenv("APPDATA")
	if a == "" {
		return ""
	}
	return filepath.Join(a, appDataName)
}

// gameDirToDelete — папка игры из launcher.json (или папка по умолчанию).
func gameDirToDelete() string {
	dd := launcherDataDir()
	if dd == "" {
		return ""
	}
	if data, err := os.ReadFile(filepath.Join(dd, "launcher.json")); err == nil {
		var c struct {
			GameDir string `json:"gameDir"`
		}
		if json.Unmarshal(data, &c) == nil && strings.TrimSpace(c.GameDir) != "" {
			return c.GameDir
		}
	}
	return filepath.Join(dd, "game")
}

func safeToDeleteDir(p string) bool {
	if len(p) < 4 || p[1] != ':' || filepath.Dir(p) == p {
		return false
	}
	low := strings.ToLower(p)
	switch low {
	case `c:\windows`, `c:\program files`, `c:\program files (x86)`, `c:\users`:
		return false
	}
	if strings.HasPrefix(low, `c:\windows\`) || strings.HasPrefix(low, `c:\users\`) && len(strings.Split(p, string(os.PathSeparator))) < 4 {
		return false
	}
	return true
}

func doUninstall(silent bool) {
	if !silent {
		text := "Удалить «" + appNameCyr + "»?\n\nВместе с лаунчером будут полностью удалены:\n• папка игры (миры, моды, конфиги, настройки);\n• данные лаунчера и лицензия;\n• ярлыки на рабочем столе и в меню «Пуск».\n\nЭто действие нельзя отменить."
		t, _ := syscall.UTF16PtrFromString(text)
		capTitle, _ := syscall.UTF16PtrFromString(appNameCyr + " — удаление")
		// MB_YESNO | MB_ICONWARNING | MB_DEFBUTTON2: по умолчанию — «Нет»
		r, _, _ := pMessageBoxW.Call(0, uintptr(unsafe.Pointer(t)), uintptr(unsafe.Pointer(capTitle)), 0x00000004|0x00000030|0x00000100)
		if r != 6 { // IDYES
			return
		}
	}
	if d := desktopDir(); d != "" {
		_ = os.Remove(filepath.Join(d, appName+".lnk"))
	}
	if s := startMenuDir(); s != "" {
		_ = os.Remove(filepath.Join(s, appName+".lnk"))
	}
	c := exec.Command("reg.exe", "delete", `HKCU\Software\Microsoft\Windows\CurrentVersion\Uninstall\MukhosranskLauncher`, "/f")
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	_ = c.Run()
	// папка игры (миры, моды, конфиги) и данные лаунчера
	if gd := gameDirToDelete(); gd != "" && safeToDeleteDir(gd) {
		_ = os.RemoveAll(gd)
	}
	if dd := launcherDataDir(); dd != "" && safeToDeleteDir(dd) {
		_ = os.RemoveAll(dd)
	}
	dir := uninstallDir()
	// CmdLine передаём как есть: exec.Command с вложенными кавычками ломает путь с пробелами
	c2 := exec.Command("cmd.exe")
	c2.SysProcAttr = &syscall.SysProcAttr{
		HideWindow:    true,
		CreationFlags: 0x08000000,
		CmdLine:       `cmd.exe /c ping -n 2 127.0.0.1 >nul & rmdir /s /q "` + dir + `"`,
	}
	_ = c2.Start()
}

// ---------- мини-UI ----------

func mkFont(h, w int32) uintptr {
	f, _ := syscall.UTF16PtrFromString("Segoe UI")
	r, _, _ := pCreateFontW.Call(uintptr(-h), 0, 0, 0, uintptr(w), 0, 0, 0, 1, 0, 0, 5, 0, uintptr(unsafe.Pointer(f)))
	return r
}

func fRect(hdc uintptr, x, y, w, h int32, color uint32) {
	br, _, _ := pCreateSolidBrush.Call(uintptr(color))
	r := rect{x, y, x + w, y + h}
	pFillRect.Call(hdc, uintptr(unsafe.Pointer(&r)), br)
	pDeleteObject.Call(br)
}

func fRound(hdc uintptr, x, y, w, h, rad int32, color uint32) {
	br, _, _ := pCreateSolidBrush.Call(uintptr(color))
	pen, _, _ := pGetStockObject.Call(8)
	old, _, _ := pSelectObject.Call(hdc, pen)
	oldBr, _, _ := pSelectObject.Call(hdc, br)
	pRoundRect.Call(hdc, uintptr(x), uintptr(y), uintptr(x+w), uintptr(y+h), uintptr(rad*2), uintptr(rad*2))
	pSelectObject.Call(hdc, old)
	pSelectObject.Call(hdc, oldBr)
	pDeleteObject.Call(br)
}

func txt(hdc uintptr, s string, x, y, w, h int32, font uintptr, color uint32, flags uint32) {
	old, _, _ := pSelectObject.Call(hdc, font)
	pSetTextColor.Call(hdc, uintptr(color))
	pSetBkMode.Call(hdc, 1)
	t, _ := syscall.UTF16PtrFromString(s)
	r := rect{x, y, x + w, y + h}
	pDrawTextW.Call(hdc, uintptr(unsafe.Pointer(t)), ^uintptr(0), uintptr(unsafe.Pointer(&r)), uintptr(flags))
	pSelectObject.Call(hdc, old)
}

func getEditText() string {
	var buf [1024]uint16
	n, _, _ := pGetWindowTextW.Call(gEdit, uintptr(unsafe.Pointer(&buf[0])), uintptr(len(buf)))
	return syscall.UTF16ToString(buf[:n])
}

func setEditText(s string) {
	t, _ := syscall.UTF16PtrFromString(s)
	pSetWindowTextW.Call(gEdit, uintptr(unsafe.Pointer(t)))
}

func inRect(x, y, rx, ry, rw, rh int32) bool {
	return x >= rx && x <= rx+rw && y >= ry && y <= ry+rh
}

func hitTest(x, y int32) string {
	if gBusy {
		return ""
	}
	if inRect(x, y, mainX, mainY, mainW, mainH) {
		return "main" // «УСТАНОВИТЬ» или «ЗАКРЫТЬ» после установки
	}
	if gDone {
		return ""
	}
	if inRect(x, y, bx, by, bw, bh) {
		return "browse"
	}
	for i := 0; i < 3; i++ {
		yy := int32(cbY0 + i*cbStep)
		if x >= cbX-4 && x <= cw-30 && y >= yy-6 && y <= yy+24 {
			return fmt.Sprintf("cb%d", i+1)
		}
	}
	return ""
}

func browseFolder(owner uintptr, current string) string {
	gBrowseDir = syscall.StringToUTF16(current)
	title, _ := syscall.UTF16PtrFromString("Выберите папку для установки " + appNameCyr)
	var display [260]uint16
	bi := browseInfo{
		hwndOwner:      owner,
		pszDisplayName: &display[0],
		lpszTitle:      title,
		ulFlags:        0x00000001 | 0x00000010 | 0x00000040, // RETURNONLYFSDIRS | EDITBOX | NEWDIALOGSTYLE
		lpfn:           gBrowseCB,
	}
	pidl, _, _ := pSHBrowseForFolderW.Call(uintptr(unsafe.Pointer(&bi)))
	if pidl == 0 {
		return ""
	}
	defer pCoTaskMemFree.Call(pidl)
	var buf [260]uint16
	ok, _, _ := pSHGetPathFromIDListW.Call(pidl, uintptr(unsafe.Pointer(&buf[0])))
	if ok == 0 {
		return ""
	}
	return syscall.UTF16ToString(buf[:])
}

func startInstall(hwnd uintptr) {
	dir, err := normInstallDir(getEditText())
	if err != nil {
		gStatus = err.Error()
		gStatusErr = true
		pInvalidateRect.Call(hwnd, 0, 0)
		return
	}
	gBusy = true
	gStatusErr = false
	gStatus = "Установка в «" + dir + "»…"
	gInstallDir = dir
	pInvalidateRect.Call(hwnd, 0, 0)
	pUpdateWindow.Call(hwnd)
	opts := gOpts
	go func() {
		gResErr = doInstall(dir, opts)
		pPostMessageW.Call(hwnd, wmInstallDone, 0, 0)
	}()
}

func wndProc(hwnd uintptr, message uintptr, wParam, lParam uintptr) uintptr {
	switch uint32(message) {
	case wmEraseBkg:
		return 1
	case wmCtlColorEdit:
		hdc := wParam
		pSetTextColor.Call(hdc, uintptr(rgb(244, 246, 252)))
		pSetBkColor.Call(hdc, uintptr(rgb(22, 25, 38)))
		return gBrushEdit
	case wmInstallDone:
		gBusy = false
		if gResErr != nil {
			gStatus = "Ошибка: " + gResErr.Error()
			gStatusErr = true
		} else {
			gDone = true
			gStatus = "Готово! " + appNameCyr + " установлен."
			gStatusErr = false
			if gOpts.run {
				exe := filepath.Join(gInstallDir, "MukhosranskLauncher.exe")
				_ = exec.Command(exe).Start()
			}
		}
		pInvalidateRect.Call(hwnd, 0, 0)
		pUpdateWindow.Call(hwnd)
		return 0
	case wmPaint:
		var ps paintStruct
		hdc, _, _ := pBeginPaint.Call(hwnd, uintptr(unsafe.Pointer(&ps)))
		fRect(hdc, 0, 0, cw, ch, rgb(14, 16, 24))
		fRect(hdc, 0, 0, cw, 4, rgb(232, 84, 48))
		txt(hdc, appName, 30, 20, cw-60, 36, gFonts[0], rgb(244, 246, 252), dtVCenter|dtSingleLine)
		txt(hdc, appNameCyr+" v"+appVer+" — установка лаунчера", 30, 56, cw-60, 22, gFonts[1], rgb(166, 172, 196), dtVCenter|dtSingleLine)
		txt(hdc, "Папка установки:", 30, 98, cw-60, 18, gFonts[2], rgb(108, 114, 140), dtVCenter|dtSingleLine)
		// рамка поля пути
		fRect(hdc, ex-2, ey-2, ew+4, eh+4, rgb(52, 57, 84))
		fRect(hdc, ex-1, ey-1, ew+2, eh+2, rgb(22, 25, 38))
		// кнопка «Обзор…»
		bcol := uint32(rgb(34, 38, 58))
		if gHover == "browse" {
			bcol = rgb(52, 58, 88)
		}
		if gBusy || gDone {
			bcol = rgb(26, 29, 44)
		}
		fRound(hdc, bx, by, bw, bh, 10, bcol)
		tcol := uint32(rgb(230, 234, 246))
		if gBusy || gDone {
			tcol = rgb(120, 126, 150)
		}
		txt(hdc, "ОБЗОР…", bx, by, bw, bh, gFonts[2], tcol, dtCenter|dtVCenter|dtSingleLine)
		// галочки
		items := []struct {
			on    bool
			label string
			id    string
		}{
			{gOpts.desktop, "Создать ярлык на рабочем столе", "cb1"},
			{gOpts.startMenu, "Создать ярлык в меню «Пуск»", "cb2"},
			{gOpts.run, "Запустить лаунчер после установки", "cb3"},
		}
		for i, it := range items {
			yy := int32(cbY0 + i*cbStep)
			boxCol := uint32(rgb(30, 34, 52))
			if it.on {
				boxCol = rgb(232, 84, 48)
			}
			if gHover == it.id && !gBusy && !gDone {
				boxCol = rgb(244, 104, 66)
			}
			if gBusy || gDone {
				if it.on {
					boxCol = rgb(150, 80, 60)
				} else {
					boxCol = rgb(26, 29, 44)
				}
			}
			fRound(hdc, cbX, yy, 20, 20, 5, boxCol)
			if it.on {
				txt(hdc, "✓", cbX, yy-1, 20, 20, gFonts[2], rgb(16, 18, 28), dtCenter|dtVCenter|dtSingleLine)
			}
			lcol := uint32(rgb(200, 206, 224))
			if gBusy || gDone {
				lcol = rgb(110, 116, 140)
			}
			txt(hdc, it.label, cbX+32, yy-2, cw-cbX-32-30, 24, gFonts[1], lcol, dtVCenter|dtSingleLine)
		}
		// статус
		if gStatus != "" {
			scol := rgb(80, 226, 130)
			if gStatusErr {
				scol = rgb(236, 96, 90)
			}
			txt(hdc, gStatus, 30, 296, cw-60, 22, gFonts[1], scol, dtCenter|dtVCenter|dtSingleLine|dtEndEllipsis)
		}
		// главная кнопка
		btnCol := uint32(rgb(232, 84, 48))
		label := "УСТАНОВИТЬ"
		if gDone {
			btnCol = rgb(70, 140, 90)
			label = "ЗАКРЫТЬ"
		} else if gBusy {
			btnCol = rgb(120, 72, 56)
			label = "УСТАНОВКА…"
		} else if gHover == "main" {
			btnCol = rgb(244, 104, 66)
		}
		fRound(hdc, mainX, mainY, mainW, mainH, 14, btnCol)
		txt(hdc, label, mainX, mainY, mainW, mainH, gFonts[3], rgb(12, 13, 20), dtCenter|dtVCenter|dtSingleLine)
		pEndPaint.Call(hwnd, uintptr(unsafe.Pointer(&ps)))
		return 0
	case wmMouseMove:
		x := int32(int16(lParam & 0xFFFF))
		y := int32(int16((lParam >> 16) & 0xFFFF))
		h := hitTest(x, y)
		if h != gHover {
			gHover = h
			pInvalidateRect.Call(hwnd, 0, 0)
		}
		return 0
	case wmLBDown:
		x := int32(int16(lParam & 0xFFFF))
		y := int32(int16((lParam >> 16) & 0xFFFF))
		switch hitTest(x, y) {
		case "browse":
			if p := browseFolder(hwnd, getEditText()); p != "" {
				p = filepath.Clean(p)
				if !strings.EqualFold(filepath.Base(p), appDirName) {
					p = filepath.Join(p, appDirName)
				}
				setEditText(p)
				pSendMessageW.Call(gEdit, 0x00B1, 0, ^uintptr(0)) // EM_SETSEL: выделить всё
				pSetFocus.Call(gEdit)
				gStatus = ""
				gStatusErr = false
				pInvalidateRect.Call(hwnd, 0, 0)
			}
		case "cb1":
			gOpts.desktop = !gOpts.desktop
			pInvalidateRect.Call(hwnd, 0, 0)
		case "cb2":
			gOpts.startMenu = !gOpts.startMenu
			pInvalidateRect.Call(hwnd, 0, 0)
		case "cb3":
			gOpts.run = !gOpts.run
			pInvalidateRect.Call(hwnd, 0, 0)
		case "main":
			if inRect(x, y, mainX, mainY, mainW, mainH) {
				if gDone {
					pDestroyWindow.Call(hwnd)
				} else if !gBusy {
					startInstall(hwnd)
				}
			}
		}
		return 0
	case wmSetCursor:
		var cur uintptr
		if (lParam & 0xFFFF) == 1 && gHover != "" {
			cur, _, _ = pLoadCursorW.Call(0, 32649) // IDC_HAND
		} else {
			cur, _, _ = pLoadCursorW.Call(0, 32512) // IDC_ARROW
		}
		pSetCursor.Call(cur)
		return 1
	case wmClose:
		pDestroyWindow.Call(hwnd)
		return 0
	case wmDestroy:
		pPostQuitMessage.Call(0)
		return 0
	}
	r, _, _ := pDefWindowProcW.Call(hwnd, message, wParam, lParam)
	return r
}

func main() {
	// Цикл сообщений Win32 должен идти на одном потоке ОС, иначе окно «Не отвечает».
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	self, _ := os.Executable()
	lower := strings.ToLower(filepath.Base(self))
	isUninstall := strings.Contains(lower, "uninstall") || (len(os.Args) > 1 && strings.EqualFold(os.Args[1], "/uninstall"))
	silent := false
	for _, a := range os.Args[1:] {
		if strings.EqualFold(a, "/S") || strings.EqualFold(a, "/silent") {
			silent = true
		}
	}
	if isUninstall {
		doUninstall(silent)
		return
	}
	if silent {
		dir := defaultInstallDir()
		if d := argInstallDir(); d != "" {
			dir = d
		}
		dir, err := normInstallDir(dir)
		if err != nil {
			os.Exit(1)
		}
		if err := doInstall(dir, installOpts{desktop: true, startMenu: true}); err != nil {
			os.Exit(1)
		}
		return
	}

	pSetProcessDPIAware.Call()
	pCoInitializeEx.Call(0, 2) // COINIT_APARTMENTTHREADED — для SHBrowseForFolder
	gFonts[0] = mkFont(28, 800)
	gFonts[1] = mkFont(13, 400)
	gFonts[2] = mkFont(12, 700)
	gFonts[3] = mkFont(16, 800)
	gBrushEdit, _, _ = pCreateSolidBrush.Call(uintptr(rgb(22, 25, 38)))
	gBrowseCB = syscall.NewCallback(func(hwnd uintptr, umsg uintptr, lparam uintptr, lpdata uintptr) uintptr {
		if umsg == 1 && len(gBrowseDir) > 0 { // BFFM_INITIALIZED
			pSendMessageW.Call(hwnd, 0x0467, 1, uintptr(unsafe.Pointer(&gBrowseDir[0]))) // BFFM_SETSELECTIONW
		}
		return 0
	})

	hInst, _, _ := pGetModuleHandleW.Call(0)
	cls, _ := syscall.UTF16PtrFromString(setupClass)
	title, _ := syscall.UTF16PtrFromString(setupTitle)
	wc := wndClassEx{
		cbSize:        uint32(unsafe.Sizeof(wndClassEx{})),
		lpfnWndProc:   syscall.NewCallback(wndProc),
		hInstance:     hInst,
		lpszClassName: cls,
	}
	pRegisterClassExW.Call(uintptr(unsafe.Pointer(&wc))) // 0 — класс уже зарегистрирован, не страшно
	style := uint32(wsOverlapped | wsCaption | wsSysMenu | wsMinimizeBox | wsVisible)
	hwnd, _, _ := pCreateWindowExW.Call(0, uintptr(unsafe.Pointer(cls)), uintptr(unsafe.Pointer(title)),
		uintptr(style), 400, 300, uintptr(cw+16), uintptr(ch+39), 0, 0, hInst, 0)
	if hwnd == 0 {
		return
	}
	gHwnd = hwnd

	// поле ввода пути установки
	editCls, _ := syscall.UTF16PtrFromString("EDIT")
	gEdit, _, _ = pCreateWindowExW.Call(0, uintptr(unsafe.Pointer(editCls)), 0,
		uintptr(wsChild|wsVisible|wsTabStop|esAutoHScroll),
		uintptr(ex), uintptr(ey), uintptr(ew), uintptr(eh), hwnd, 0, hInst, 0)
	if gEdit != 0 {
		pSendMessageW.Call(gEdit, 0x0030, gFonts[1], 1) // WM_SETFONT
		setEditText(defaultInstallDir())
		pSendMessageW.Call(gEdit, 0x00B1, 0, ^uintptr(0)) // EM_SETSEL: выделить весь путь
	}

	pShowWindow.Call(hwnd, 5)
	pUpdateWindow.Call(hwnd)
	if gEdit != 0 {
		pSetFocus.Call(gEdit)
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
	_ = pDeleteDC
}
