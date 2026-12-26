package main

import (
	"crypto/sha1"
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"fmt"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync/atomic"
	"time"
)

var httpClient = &http.Client{
	Timeout: 10 * time.Minute,
	Transport: &http.Transport{
		Proxy:                 http.ProxyFromEnvironment,
		ResponseHeaderTimeout: 30 * time.Second,
		IdleConnTimeout:       90 * time.Second,
		ForceAttemptHTTP2:     true,
		MaxIdleConnsPerHost:   4,
	},
}

// Колбэк прогресса загрузки для интерфейса (устанавливается на время скачивания мода).
var dlProgressSink atomic.Value

// Флаг отмены текущей загрузки (кнопка «СТОП» в лаунчере).
var abortDownloads atomic.Bool

const errUserAbort = "отменено пользователем"

func setDownloadProgress(fn func(done, total int64)) {
	if fn == nil {
		dlProgressSink.Store((func(int64, int64))(nil))
		return
	}
	dlProgressSink.Store(fn)
}

func reportDownload(done, total int64) {
	if f, ok := dlProgressSink.Load().(func(int64, int64)); ok && f != nil {
		f(done, total)
	}
}

func fmtMB(b int64) string {
	if b < 0 {
		return "?"
	}
	return fmt.Sprintf("%.1f МБ", float64(b)/1048576)
}

const userAgent = "MukhosranskLauncher/2.2.2"

func httpGet(url string) (*http.Response, error) {
	if abortDownloads.Load() {
		return nil, errors.New(errUserAbort)
	}
	req, err := http.NewRequest(http.MethodGet, url, nil)
	if err != nil {
		return nil, err
	}
	req.Header.Set("User-Agent", userAgent)
	return httpClient.Do(req)
}

func httpGetBytes(url string) ([]byte, error) {
	var lastErr error
	for attempt := 0; attempt < 3; attempt++ {
		resp, err := httpGet(url)
		if err == nil {
			data, rerr := io.ReadAll(resp.Body)
			resp.Body.Close()
			if rerr == nil && resp.StatusCode >= 200 && resp.StatusCode < 300 {
				return data, nil
			}
			lastErr = fmt.Errorf("GET %s: HTTP %d", url, resp.StatusCode)
		} else {
			lastErr = err
		}
		time.Sleep(time.Duration(attempt+1) * 700 * time.Millisecond)
	}
	return nil, lastErr
}

func fileHash(path, kind string) (string, error) {
	f, err := os.Open(path)
	if err != nil {
		return "", err
	}
	defer f.Close()
	if kind == "sha256" {
		h := sha256.New()
		if _, err := io.Copy(h, f); err != nil {
			return "", err
		}
		return hex.EncodeToString(h.Sum(nil)), nil
	}
	h := sha1.New()
	if _, err := io.Copy(h, f); err != nil {
		return "", err
	}
	return hex.EncodeToString(h.Sum(nil)), nil
}

func verifyFile(path, expected, kind string) bool {
	if expected == "" {
		return false
	}
	got, err := fileHash(path, kind)
	if err != nil {
		return false
	}
	return strings.EqualFold(got, expected)
}

// downloadFile скачивает url в dest, проверяя хэш (sha1/sha256). Если файл уже есть и хэш совпадает — пропускает.
func downloadFile(url, dest, expectedHash, kind string) error {
	return downloadFileProgress(url, dest, expectedHash, kind, reportDownload)
}

// downloadFileProgress — как downloadFile, но с отчётом прогресса (done/total, total может быть -1)
// и защитой от «зависшего» соединения: если 40 секунд не приходит ни байта, попытка прерывается и повторяется.
func downloadFileProgress(url, dest, expectedHash, kind string, progress func(done, total int64)) error {
	if expectedHash != "" && verifyFile(dest, expectedHash, kind) {
		if progress != nil {
			if st, err := os.Stat(dest); err == nil {
				progress(st.Size(), st.Size())
			}
		}
		return nil
	}
	if err := os.MkdirAll(filepath.Dir(dest), 0o755); err != nil {
		return err
	}
	tmp := dest + ".tmp"
	var lastErr error
	for attempt := 0; attempt < 3; attempt++ {
		if abortDownloads.Load() {
			return errors.New(errUserAbort)
		}
		_ = os.Remove(tmp)
		resp, err := httpGet(url)
		if err != nil {
			lastErr = err
			time.Sleep(time.Duration(attempt+1) * 600 * time.Millisecond)
			continue
		}
		if resp.StatusCode < 200 || resp.StatusCode >= 300 {
			resp.Body.Close()
			lastErr = fmt.Errorf("GET %s: HTTP %d", url, resp.StatusCode)
			time.Sleep(time.Duration(attempt+1) * 600 * time.Millisecond)
			continue
		}
		out, err := os.Create(tmp)
		if err != nil {
			resp.Body.Close()
			return err
		}
		var h1 = sha1.New()
		var h256 = sha256.New()
		var hasher io.Writer = h1
		if kind == "sha256" {
			hasher = h256
		}
		total := resp.ContentLength
		if progress != nil {
			progress(0, total)
		}
		// Сторож: если данные перестали приходить — закрываем тело ответа, чтобы read не висел вечно.
		var stalled atomic.Bool
		timer := time.AfterFunc(40*time.Second, func() {
			stalled.Store(true)
			resp.Body.Close()
		})
		buf := make([]byte, 64*1024)
		var written int64
		var lastReport time.Time
		var copyErr error
		for {
			if abortDownloads.Load() {
				copyErr = errors.New(errUserAbort)
				break
			}
			n, rerr := resp.Body.Read(buf)
			if n > 0 {
				timer.Reset(40 * time.Second)
				if _, werr := out.Write(buf[:n]); werr != nil {
					copyErr = werr
					break
				}
				_, _ = hasher.Write(buf[:n])
				written += int64(n)
				if progress != nil && time.Since(lastReport) >= 250*time.Millisecond {
					lastReport = time.Now()
					progress(written, total)
				}
			}
			if rerr != nil {
				if rerr != io.EOF {
					copyErr = rerr
				}
				break
			}
		}
		timer.Stop()
		resp.Body.Close()
		closeErr := out.Close()
		if stalled.Load() && copyErr == nil {
			copyErr = errors.New("соединение зависло: нет данных 40 секунд")
		}
		if copyErr != nil || closeErr != nil {
			_ = os.Remove(tmp)
			lastErr = errors.Join(copyErr, closeErr)
			time.Sleep(time.Duration(attempt+1) * 600 * time.Millisecond)
			continue
		}
		if progress != nil {
			progress(written, total)
		}
		if expectedHash != "" {
			var got string
			if kind == "sha256" {
				got = hex.EncodeToString(h256.Sum(nil))
			} else {
				got = hex.EncodeToString(h1.Sum(nil))
			}
			if !strings.EqualFold(got, expectedHash) {
				_ = os.Remove(tmp)
				lastErr = fmt.Errorf("хэш не совпал для %s", filepath.Base(dest))
				continue
			}
		}
		if err := os.Rename(tmp, dest); err != nil {
			_ = os.Remove(tmp)
			lastErr = err
			continue
		}
		return nil
	}
	return lastErr
}
