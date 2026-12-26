package main

import (
	"strings"
	"syscall"
	"time"
	"unsafe"
)

var (
	giEnumWindows              = user32.NewProc("EnumWindows")
	giGetWindowThreadProcessId = user32.NewProc("GetWindowThreadProcessId")
	giIsWindowVisible          = user32.NewProc("IsWindowVisible")
	giGetWindowTextW           = user32.NewProc("GetWindowTextW")
	giSendMessageW             = user32.NewProc("SendMessageW")
)

// watchGameWindowIcon ждёт появления окна Minecraft у процесса игры (javaw) и подменяет
// иконку окна и панели задач (в том числе маленькую иконку внизу) на логотип клиента.
func watchGameWindowIcon(pid int) {
	loadAppIcons()
	if iconBig == 0 && iconSm == 0 {
		return
	}
	done := false
	cb := syscall.NewCallback(func(hwnd uintptr, lparam uintptr) uintptr {
		if done {
			return 0
		}
		var wpid uint32
		giGetWindowThreadProcessId.Call(hwnd, uintptr(unsafe.Pointer(&wpid)))
		if int(wpid) != pid {
			return 1
		}
		vis, _, _ := giIsWindowVisible.Call(hwnd)
		if vis == 0 {
			return 1
		}
		var buf [256]uint16
		n, _, _ := giGetWindowTextW.Call(hwnd, uintptr(unsafe.Pointer(&buf[0])), 256)
		if n == 0 {
			return 1
		}
		title := syscall.UTF16ToString(buf[:n])
		if strings.Contains(title, "Мухосранск") || strings.Contains(title, "Minecraft") || strings.Contains(title, "Mukhosransk") {
			const wmSetIcon = 0x0080
			if iconBig != 0 {
				giSendMessageW.Call(hwnd, wmSetIcon, 1, iconBig) // ICON_BIG
			}
			if iconSm != 0 {
				giSendMessageW.Call(hwnd, wmSetIcon, 0, iconSm) // ICON_SMALL
			}
			done = true
			return 0
		}
		return 1
	})
	deadline := time.Now().Add(5 * time.Minute)
	for time.Now().Before(deadline) && !done {
		giEnumWindows.Call(cb, 0)
		if done {
			return
		}
		time.Sleep(400 * time.Millisecond)
	}
}
