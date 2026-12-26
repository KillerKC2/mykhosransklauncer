package main

import (
	"archive/zip"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"strings"
)

// JDK 21 (Temurin) для Windows x64: API Adoptium отдаёт редирект на актуальный zip-архив.
// Нужен именно JDK, а не JRE: в нём есть javac для компиляции .java-модулей на лету.
const jre21URL = "https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jdk/hotspot/normal/eclipse?project=jdk"

// ensureJava ищет Java 21+, а если её нет — скачивает Temurin JRE 21
// в <папка игры>\runtime\temurin21 (findJava уже умеет находить её оттуда).
func (e *Engine) ensureJava(cfg *Config) (string, error) {
	if javaw, err := findJava(cfg); err == nil {
		return javaw, nil
	}
	runtimeDir := filepath.Join(cfg.GameDir, "runtime")
	zipPath := filepath.Join(runtimeDir, "jre21.zip")
	extractDir := filepath.Join(runtimeDir, "temurin21")

	e.setStage("Скачивание Java 21 (JDK)", 0.90)
	e.logf("Java 21 не найдена — скачиваю Temurin JDK 21 (~190 МБ, с компилятором javac для модулей)…")
	if err := downloadFile(jre21URL, zipPath, "", ""); err != nil {
		return "", fmt.Errorf("не удалось скачать Java 21: %w", err)
	}
	e.logf("Распаковка Java 21…")
	_ = os.RemoveAll(extractDir)
	if err := unzipTo(zipPath, extractDir); err != nil {
		return "", fmt.Errorf("не удалось распаковать Java 21: %w", err)
	}
	_ = os.Remove(zipPath)

	if javaw, err := findJava(cfg); err == nil {
		e.logf("Java 21 установлена: %s", javaw)
		return javaw, nil
	}
	// запасной вариант: ищем javaw.exe прямо в распакованной папке
	var found string
	_ = filepath.Walk(extractDir, func(p string, info os.FileInfo, err error) error {
		if err == nil && info != nil && !info.IsDir() && strings.EqualFold(info.Name(), "javaw.exe") && found == "" {
			found = p
		}
		return nil
	})
	if found != "" {
		e.logf("Java 21 установлена: %s", found)
		return found, nil
	}
	return "", fmt.Errorf("Java 21 не найдена даже после установки")
}

// unzipTo распаковывает zip-архив в destDir (с защитой от path traversal).
func unzipTo(zipPath, destDir string) error {
	zr, err := zip.OpenReader(zipPath)
	if err != nil {
		return err
	}
	defer zr.Close()
	if err := os.MkdirAll(destDir, 0o755); err != nil {
		return err
	}
	cleanBase := filepath.Clean(destDir) + string(os.PathSeparator)
	for _, f := range zr.File {
		target := filepath.Join(destDir, filepath.FromSlash(f.Name))
		cleanTarget := filepath.Clean(target)
		if cleanTarget != filepath.Clean(destDir) && !strings.HasPrefix(cleanTarget, cleanBase) {
			continue
		}
		if f.FileInfo().IsDir() {
			_ = os.MkdirAll(cleanTarget, 0o755)
			continue
		}
		if err := os.MkdirAll(filepath.Dir(cleanTarget), 0o755); err != nil {
			return err
		}
		rc, err := f.Open()
		if err != nil {
			return err
		}
		out, err := os.OpenFile(cleanTarget, os.O_CREATE|os.O_WRONLY|os.O_TRUNC, 0o755)
		if err != nil {
			rc.Close()
			return err
		}
		_, copyErr := io.Copy(out, rc)
		out.Close()
		rc.Close()
		if copyErr != nil {
			return copyErr
		}
	}
	return nil
}
