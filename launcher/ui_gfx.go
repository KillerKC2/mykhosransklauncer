package main

import (
	"math"
	"sync"
	"unsafe"
)

var (
	solidOnce sync.Once
	solidDC   uintptr
	solidBits uintptr
)

// makeDibDC создаёт 32-битный top-down DIB (premultiplied BGRA) из буфера и возвращает memory DC.
func makeDibDC(w, h int32, buf []byte) uintptr {
	if w <= 0 || h <= 0 {
		return 0
	}
	bi := bitmapInfoHeader{biSize: 40, biWidth: w, biHeight: -h, biPlanes: 1, biBitCount: 32}
	hdc, _, _ := pGetDC.Call(0)
	var bits uintptr
	hbmp, _, _ := pCreateDIBSection.Call(hdc, uintptr(unsafe.Pointer(&bi)), 0, uintptr(unsafe.Pointer(&bits)), 0, 0)
	if hbmp == 0 || bits == 0 {
		return 0
	}
	if len(buf) > 0 {
		copy(unsafe.Slice((*byte)(unsafe.Pointer(bits)), int(w*h*4)), buf)
	}
	dc, _, _ := pCreateCompatibleDC.Call(0)
	if dc == 0 {
		return 0
	}
	_, _, _ = pSelectObject.Call(dc, hbmp)
	return dc
}

func initSolid() {
	solidOnce.Do(func() {
		bi := bitmapInfoHeader{biSize: 40, biWidth: 1, biHeight: -1, biPlanes: 1, biBitCount: 32}
		hdc, _, _ := pGetDC.Call(0)
		hbmp, _, _ := pCreateDIBSection.Call(hdc, uintptr(unsafe.Pointer(&bi)), 0,
			uintptr(unsafe.Pointer(&solidBits)), 0, 0)
		if hbmp == 0 || solidBits == 0 {
			return
		}
		dc, _, _ := pCreateCompatibleDC.Call(0)
		if dc == 0 {
			return
		}
		_, _, _ = pSelectObject.Call(dc, hbmp)
		solidDC = dc
	})
}

type glowImg struct {
	dc   uintptr
	w, h int32
}

var glowCache = map[uint32]*glowImg{}

// getGlow — радиальный градиент цвета (кеш по цвету).
func getGlow(color uint32) *glowImg {
	if g, ok := glowCache[color]; ok {
		return g
	}
	const size = 128
	cr := float64(color & 0xFF)
	cg := float64((color >> 8) & 0xFF)
	cb := float64((color >> 16) & 0xFF)
	buf := make([]byte, size*size*4)
	for y := 0; y < size; y++ {
		for x := 0; x < size; x++ {
			dx := (float64(x)+0.5)/size*2 - 1
			dy := (float64(y)+0.5)/size*2 - 1
			d := math.Sqrt(dx*dx + dy*dy)
			if d > 1 {
				d = 1
			}
			a := 1 - d
			a = a * a
			if a <= 0 {
				continue
			}
			i := (y*size + x) * 4
			buf[i] = byte(cb * a)
			buf[i+1] = byte(cg * a)
			buf[i+2] = byte(cr * a)
			buf[i+3] = byte(255 * a)
		}
	}
	dc := makeDibDC(size, size, buf)
	if dc == 0 {
		return nil
	}
	g := &glowImg{dc: dc, w: size, h: size}
	glowCache[color] = g
	return g
}

// drawGlow — мягкое цветное свечение (AlphaBlend с AC_SRC_ALPHA и общей альфой).
func drawGlow(hdc uintptr, cx, cy, radius int32, color uint32, alpha uint8) {
	if alpha == 0 || radius <= 0 {
		return
	}
	g := getGlow(color)
	if g == nil {
		return
	}
	bf := uintptr(alpha)<<16 | 1<<24
	_, _, _ = pAlphaBlend.Call(hdc, uintptr(cx-radius), uintptr(cy-radius), uintptr(radius*2), uintptr(radius*2),
		g.dc, 0, 0, uintptr(g.w), uintptr(g.h), bf)
}

type shapeImg struct {
	dc     uintptr
	tw, th int32
}

var shapeCache = map[uint64]*shapeImg{}

// getShapeMask — маска скруглённого прямоугольника (premultiplied) для полупрозрачных скруглённых заливок.
func getShapeMask(hdc uintptr, w, h, radius int32, key uint64) *shapeImg {
	k := key ^ uint64(uint32(w))<<36 ^ uint64(uint32(h))<<20 ^ uint64(uint32(radius))<<4
	if g, ok := shapeCache[k]; ok {
		return g
	}
	if w < 1 || h < 1 || w > 640 || h > 640 || len(shapeCache) > 64 {
		return nil
	}
	color := uint32(key & 0xFFFFFF)
	cr := float64(color & 0xFF)
	cg := float64((color >> 8) & 0xFF)
	cb := float64((color >> 16) & 0xFF)
	r := float64(radius)
	if r > float64(w)/2 {
		r = float64(w) / 2
	}
	if r > float64(h)/2 {
		r = float64(h) / 2
	}
	buf := make([]byte, w*h*4)
	for y := int32(0); y < h; y++ {
		for x := int32(0); x < w; x++ {
			fx := float64(x) + 0.5
			fy := float64(y) + 0.5
			dx := math.Max(r-fx, fx-(float64(w)-r))
			dy := math.Max(r-fy, fy-(float64(h)-r))
			if dx < 0 {
				dx = 0
			}
			if dy < 0 {
				dy = 0
			}
			a := 1.0
			if dx > 0 && dy > 0 {
				d := math.Sqrt(dx*dx + dy*dy)
				a = 1 - math.Max(0, math.Min(1, d-r+0.5))
			}
			if a <= 0 {
				continue
			}
			i := (int(y)*int(w) + int(x)) * 4
			buf[i] = byte(cb * a)
			buf[i+1] = byte(cg * a)
			buf[i+2] = byte(cr * a)
			buf[i+3] = byte(255 * a)
		}
	}
	dc := makeDibDC(w, h, buf)
	if dc == 0 {
		return nil
	}
	g := &shapeImg{dc: dc, tw: w, th: h}
	shapeCache[k] = g
	return g
}
