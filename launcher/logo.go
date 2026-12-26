package main

import (
	"bytes"
	_ "embed"
	"image/png"
	"os"
	"path/filepath"
	"sync"
	"syscall"
	"unsafe"
)

//go:embed assets/logo.png
var logoPNG []byte

//go:embed assets/logo.ico
var logoICO []byte

var (
	pCreateDIBSection = gdi32.NewProc("CreateDIBSection")
	pLoadImageW       = user32.NewProc("LoadImageW")
	pGetDC            = user32.NewProc("GetDC")
	msimg32           = syscall.NewLazyDLL("msimg32.dll")
	pAlphaBlend       = msimg32.NewProc("AlphaBlend")
)

type bitmapInfoHeader struct {
	biSize          uint32
	biWidth         int32
	biHeight        int32
	biPlanes        uint16
	biBitCount      uint16
	biCompression   uint32
	biSizeImage     uint32
	biXPelsPerMeter int32
	biYPelsPerMeter int32
	biClrUsed       uint32
	biClrImportant  uint32
}

var (
	logoOnce sync.Once
	logoDC   uintptr
	logoW    int32
	logoH    int32
	iconBig  uintptr
	iconSm   uintptr
)

// initLogo готовит 32-битный DIB с логотипом (premultiplied BGRA) и скруглённой маской.
func initLogo() {
	logoOnce.Do(func() {
		img, err := png.Decode(bytes.NewReader(logoPNG))
		if err != nil || img == nil {
			return
		}
		b := img.Bounds()
		w, h := b.Dx(), b.Dy()
		if w <= 0 || h <= 0 {
			return
		}
		bi := bitmapInfoHeader{
			biSize:        40,
			biWidth:       int32(w),
			biHeight:      int32(-h), // top-down DIB
			biPlanes:      1,
			biBitCount:    32,
			biCompression: 0,
		}
		hdcScreen, _, _ := pGetDC.Call(0)
		var bits uintptr
		hbmp, _, _ := pCreateDIBSection.Call(hdcScreen, uintptr(unsafe.Pointer(&bi)), 0,
			uintptr(unsafe.Pointer(&bits)), 0, 0)
		if hbmp == 0 || bits == 0 {
			return
		}
		px := unsafe.Slice((*byte)(unsafe.Pointer(bits)), w*h*4)
		rad := float64(w) / 6.0
		for y := 0; y < h; y++ {
			for x := 0; x < w; x++ {
				i := (y*w + x) * 4
				// маска скруглённых углов
				dx, dy := 0.0, 0.0
				if float64(x) < rad {
					dx = rad - float64(x)
				} else if float64(x) > float64(w)-rad-1 {
					dx = float64(x) - (float64(w) - rad - 1)
				}
				if float64(y) < rad {
					dy = rad - float64(y)
				} else if float64(y) > float64(h)-rad-1 {
					dy = float64(y) - (float64(h) - rad - 1)
				}
				if dx > 0 && dy > 0 && dx*dx+dy*dy > rad*rad {
					px[i+3] = 0
					continue
				}
				r, g, bb, a := img.At(b.Min.X+x, b.Min.Y+y).RGBA() // premultiplied 16-bit
				px[i] = byte(bb >> 8)
				px[i+1] = byte(g >> 8)
				px[i+2] = byte(r >> 8)
				px[i+3] = byte(a >> 8)
			}
		}
		dc, _, _ := pCreateCompatibleDC.Call(0)
		if dc == 0 {
			return
		}
		_, _, _ = pSelectObject.Call(dc, hbmp)
		logoDC = dc
		logoW = int32(w)
		logoH = int32(h)
	})
}

// drawLogo рисует встроенный логотип в квадрат size x size с альфа-смешиванием.
func drawLogo(hdc uintptr, x, y, size int32) {
	initLogo()
	if logoDC == 0 || size <= 0 {
		return
	}
	// BLENDFUNCTION: BlendOp=AC_SRC_OVER(0), BlendFlags=0, SourceConstantAlpha=255, AlphaFormat=AC_SRC_ALPHA(1)
	bf := uintptr(0x01FF0000)
	_, _, _ = pAlphaBlend.Call(hdc, uintptr(x), uintptr(y), uintptr(size), uintptr(size),
		logoDC, 0, 0, uintptr(logoW), uintptr(logoH), bf)
}

// loadAppIcons загружает HICON из встроенного ICO (через временный файл) для окна и панели задач.
func loadAppIcons() {
	path := filepath.Join(os.TempDir(), "mukhosransk-logo.ico")
	if err := os.WriteFile(path, logoICO, 0o644); err != nil {
		return
	}
	p, err := syscall.UTF16PtrFromString(path)
	if err != nil {
		return
	}
	const imageIcon = 1
	const lrLoadFromFile = 0x10
	r, _, _ := pLoadImageW.Call(0, uintptr(unsafe.Pointer(p)), imageIcon, 0, 0, lrLoadFromFile)
	iconBig = r
	r2, _, _ := pLoadImageW.Call(0, uintptr(unsafe.Pointer(p)), imageIcon, 16, 16, lrLoadFromFile)
	iconSm = r2
	if iconSm == 0 {
		iconSm = iconBig
	}
}
