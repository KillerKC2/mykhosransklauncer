package main

import (
	"archive/zip"
	"io"
	"os"
	"path/filepath"
	"strings"
	"syscall"
)

// hiddenProcAttr — запуск процессов без мелькающего окна консоли.
func hiddenProcAttr() *syscall.SysProcAttr {
	return &syscall.SysProcAttr{HideWindow: true, CreationFlags: 0x08000000} // CREATE_NO_WINDOW
}

// unzipFiltered распаковывает из jar файлы, прошедшие filter, пропуская exclude (префиксы).
func unzipFiltered(jarPath, destDir string, exclude []string, filter func(name string) bool) error {
	zr, err := zip.OpenReader(jarPath)
	if err != nil {
		return err
	}
	defer zr.Close()
	for _, f := range zr.File {
		if f.FileInfo().IsDir() {
			continue
		}
		name := f.Name
		skip := false
		for _, ex := range exclude {
			if strings.HasPrefix(name, ex) {
				skip = true
				break
			}
		}
		if skip {
			continue
		}
		if filter != nil && !filter(name) {
			continue
		}
		base := filepath.Base(name)
		dest := filepath.Join(destDir, base)
		rc, err := f.Open()
		if err != nil {
			return err
		}
		out, err := os.Create(dest)
		if err != nil {
			rc.Close()
			return err
		}
		_, copyErr := io.Copy(out, rc)
		rc.Close()
		out.Close()
		if copyErr != nil {
			return copyErr
		}
	}
	return nil
}
