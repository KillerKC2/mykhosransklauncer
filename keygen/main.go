// Мухосранск клиент — генератор лицензионных ключей (Ed25519).
//
// Ключ: MUKH-XXXXX-XXXXX-... (base64 от payload(13 байт)+подпись(64 байт)).
// payload: [0] версия=1, [1..9) срок действия (unix-секунды, big-endian), [9..13) случайный ID.
// Приватный ключ (keys/private.key) хранится только у владельца и не попадает в релиз/репозиторий;
// публичный ключ (keys/public.key) встроен в лаунчер для проверки.
package main

import (
	"bufio"
	"crypto/ed25519"
	"crypto/rand"
	"encoding/base64"
	"encoding/binary"
	"encoding/hex"
	"flag"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strconv"
	"strings"
	"time"
)

const keyPrefix = "MUKH"

// expectedPubKey — публичный ключ, вшитый в лаунчер (launcher/pubkey.go).
// Если private.key в выбранной папке не от этой пары, лаунчер отклонит ключи.
const expectedPubKey = "SXnF1x/xlbP4vJLuP55d2eCqE8x8LOEwnHALj/sq2No="

func pubMatchesLauncher(dir string) bool {
	b, err := os.ReadFile(filepath.Join(dir, "public.key"))
	if err != nil {
		return false
	}
	return strings.TrimSpace(string(b)) == expectedPubKey
}

func warnIfNotLauncherKey(dir string) {
	if !pubMatchesLauncher(dir) {
		fmt.Println()
		fmt.Println("!!! ВНИМАНИЕ: ключи в", dir, "не совпадают с публичным ключом лаунчера.")
		fmt.Println("!!! Лаунчер отклонит сгенерированные ключи, пока не пересобран с новым public.key.")
		fmt.Println()
	}
}

// saveKeys дописывает ключи в файл (старые ключи не теряются).
func saveKeys(outPath, text string) error {
	if err := os.MkdirAll(filepath.Dir(outPath), 0o755); err != nil {
		return err
	}
	f, err := os.OpenFile(outPath, os.O_CREATE|os.O_WRONLY|os.O_APPEND, 0o644)
	if err != nil {
		return err
	}
	defer f.Close()
	if st, serr := f.Stat(); serr == nil && st.Size() > 0 {
		if _, err := f.WriteString("\n"); err != nil {
			return err
		}
	}
	_, err = f.WriteString(text)
	return err
}

func copyToClipboard(s string) bool {
	cmd := exec.Command("cmd.exe", "/c", "clip")
	cmd.Stdin = strings.NewReader(s)
	return cmd.Run() == nil
}

func desktopDir() string {
	home, err := os.UserHomeDir()
	if err != nil {
		return exeDir()
	}
	d := filepath.Join(home, "Desktop")
	if st, err := os.Stat(d); err == nil && st.IsDir() {
		return d
	}
	return exeDir()
}

func exeDir() string {
	exe, err := os.Executable()
	if err != nil {
		return "."
	}
	return filepath.Dir(exe)
}

func defaultKeysDir() string {
	// keys ищем рядом с exe, иначе в текущей папке
	d := filepath.Join(exeDir(), "keys")
	if _, err := os.Stat(d); err == nil {
		return d
	}
	if _, err := os.Stat("keys"); err == nil {
		return "keys"
	}
	return d
}

func mustReadKeys(dir string) (ed25519.PrivateKey, ed25519.PublicKey) {
	privB64, err := os.ReadFile(filepath.Join(dir, "private.key"))
	if err != nil {
		fail("не найден приватный ключ %s.\nСначала выполните: keygen init", filepath.Join(dir, "private.key"))
	}
	pubB64, err := os.ReadFile(filepath.Join(dir, "public.key"))
	if err != nil {
		fail("не найден публичный ключ %s", filepath.Join(dir, "public.key"))
	}
	priv, err1 := base64.StdEncoding.DecodeString(strings.TrimSpace(string(privB64)))
	pub, err2 := base64.StdEncoding.DecodeString(strings.TrimSpace(string(pubB64)))
	if err1 != nil || err2 != nil || len(priv) != ed25519.PrivateKeySize || len(pub) != ed25519.PublicKeySize {
		fail("повреждённые ключи в %s — пересоздайте через keygen init", dir)
	}
	return ed25519.PrivateKey(priv), ed25519.PublicKey(pub)
}

func fail(format string, args ...any) {
	fmt.Fprintf(os.Stderr, "Ошибка: "+format+"\n", args...)
	os.Exit(1)
}

func cmdInit(dir string, force bool) {
	_ = os.MkdirAll(dir, 0o755)
	privPath := filepath.Join(dir, "private.key")
	pubPath := filepath.Join(dir, "public.key")
	if !force {
		if _, err := os.Stat(privPath); err == nil {
			fmt.Println("Ключи уже существуют в", dir)
			fmt.Println("Публичный ключ (встроить в лаунчер, launcher/pubkey.go):")
			showPublic(pubPath)
			return
		}
	}
	pub, priv, err := ed25519.GenerateKey(rand.Reader)
	if err != nil {
		fail("генерация ключей: %v", err)
	}
	privB64 := base64.StdEncoding.EncodeToString(priv)
	pubB64 := base64.StdEncoding.EncodeToString(pub)
	if err := os.WriteFile(privPath, []byte(privB64), 0o600); err != nil {
		fail("запись private.key: %v", err)
	}
	if err := os.WriteFile(pubPath, []byte(pubB64), 0o644); err != nil {
		fail("запись public.key: %v", err)
	}
	fmt.Println("Создана новая пара ключей в", dir)
	fmt.Println("  private.key — СЕКРЕТНЫЙ. Никому не давайте и не коммитьте в git!")
	fmt.Println("  public.key  — публичный, его можно встраивать в лаунчер.")
	showPublic(pubPath)
}

func showPublic(pubPath string) {
	b, err := os.ReadFile(pubPath)
	if err != nil {
		return
	}
	pub := strings.TrimSpace(string(b))
	fmt.Println()
	fmt.Println("Публичный ключ (base64):")
	fmt.Println(" ", pub)
	fmt.Println()
	fmt.Println("Строка для launcher/pubkey.go:")
	fmt.Printf("  const licensePublicKey = %q\n", pub)
	fmt.Println("Или пересборка лаунчера с ключом:")
	fmt.Printf("  go build -ldflags \"-X main.licensePublicKey=%s\" -o RealLyVisuals.exe .\n", pub)
}

func makeKey(priv ed25519.PrivateKey, days int) (string, time.Time, string) {
	payload := make([]byte, 13)
	payload[0] = 1
	exp := time.Now().Add(time.Duration(days) * 24 * time.Hour)
	binary.BigEndian.PutUint64(payload[1:9], uint64(exp.Unix()))
	_, _ = rand.Read(payload[9:13])
	sig := ed25519.Sign(priv, payload)
	blob := append(append([]byte{}, payload...), sig...)
	raw := base64.RawStdEncoding.EncodeToString(blob)
	var b strings.Builder
	b.WriteString(keyPrefix)
	for i := 0; i < len(raw); i += 5 {
		end := i + 5
		if end > len(raw) {
			end = len(raw)
		}
		b.WriteString("-")
		b.WriteString(raw[i:end])
	}
	return b.String(), exp, hex.EncodeToString(payload[9:13])
}

func parseKey(key string) ([]byte, error) {
	s := strings.TrimSpace(key)
	s = strings.ReplaceAll(s, "\r", "")
	s = strings.ReplaceAll(s, "\n", "")
	s = strings.ReplaceAll(s, " ", "")
	if len(s) >= len(keyPrefix) && strings.EqualFold(s[:len(keyPrefix)], keyPrefix) {
		s = s[len(keyPrefix):]
	}
	s = strings.NewReplacer("-", "", "_", "").Replace(s)
	blob, err := base64.RawStdEncoding.DecodeString(strings.TrimRight(s, "="))
	if err != nil {
		return nil, fmt.Errorf("ключ повреждён (base64): %w", err)
	}
	if len(blob) != 13+ed25519.SignatureSize {
		return nil, fmt.Errorf("неверная длина ключа (%d байт)", len(blob))
	}
	return blob, nil
}

func verifyKey(pub ed25519.PublicKey, key string) (time.Time, string, error) {
	blob, err := parseKey(key)
	if err != nil {
		return time.Time{}, "", err
	}
	payload := blob[:13]
	sig := blob[13:]
	if payload[0] != 1 {
		return time.Time{}, "", fmt.Errorf("неизвестная версия ключа: %d", payload[0])
	}
	if !ed25519.Verify(pub, payload, sig) {
		return time.Time{}, "", fmt.Errorf("подпись не совпадает (ключ не от этого генератора или изменён)")
	}
	exp := time.Unix(int64(binary.BigEndian.Uint64(payload[1:9])), 0)
	id := hex.EncodeToString(payload[9:13])
	if time.Now().After(exp) {
		return exp, id, fmt.Errorf("срок действия ключа истёк %s", exp.Format("02.01.2006"))
	}
	return exp, id, nil
}

func cmdGen(args []string) {
	fs := flag.NewFlagSet("gen", flag.ExitOnError)
	days := fs.Int("days", 30, "срок действия ключа в днях (0 = без ограничения? нет, минимум 1)")
	count := fs.Int("count", 1, "сколько ключей сгенерировать")
	user := fs.String("user", "", "пометка покупателя (пишется в файл рядом с ключом)")
	keysDir := fs.String("keys", defaultKeysDir(), "папка с private.key/public.key")
	out := fs.String("out", "", "файл для сохранения ключей (по умолчанию keys.txt рядом с exe)")
	_ = fs.Parse(args)
	if *count < 1 || *count > 1000 {
		fail("count должен быть от 1 до 1000")
	}
	if *days < 1 {
		fail("days должен быть >= 1")
	}
	priv, pub := mustReadKeys(*keysDir)
	warnIfNotLauncherKey(*keysDir)
	outPath := *out
	if outPath == "" {
		outPath = filepath.Join(exeDir(), "keys.txt")
	}
	var sb strings.Builder
	if *user != "" {
		sb.WriteString("# Покупатель: " + *user + "\n")
	}
	sb.WriteString("# Создано: " + time.Now().Format("02.01.2006 15:04") + ", срок: " + fmt.Sprintf("%d дн.", *days) + "\n")
	for i := 0; i < *count; i++ {
		k, exp, id := makeKey(priv, *days)
		// самопроверка сгенерированного ключа
		if _, _, err := verifyKey(pub, k); err != nil {
			fail("самопроверка ключа не прошла: %v", err)
		}
		line := fmt.Sprintf("%s\n  Срок до: %s   ID: %s\n", k, exp.Format("02.01.2006 15:04"), id)
		fmt.Print(line)
		sb.WriteString(line)
	}
	if err := saveKeys(outPath, sb.String()); err != nil {
		fail("запись %s: %v", outPath, err)
	}
	st, _ := os.Stat(outPath)
	if st == nil || st.Size() == 0 {
		fail("файл %s пуст — ключи не записались", outPath)
	}
	fmt.Println("Сохранено в", outPath, "("+strconv.FormatInt(st.Size(), 10)+" байт)")
}

func interactive(askMode bool) {
	fmt.Println("==============================================")
	fmt.Println("  Мухосранск клиент — генератор ключей")
	fmt.Println("==============================================")
	keysDir := defaultKeysDir()
	if _, err := os.Stat(filepath.Join(keysDir, "private.key")); err != nil {
		fmt.Println("Приватный ключ не найден рядом с keygen.exe — создаю новую пару в", keysDir)
		fmt.Println("Новая пара подойдёт лаунчеру только после пересборки с новым публичным ключом.")
		cmdInit(keysDir, false)
	}
	warnIfNotLauncherKey(keysDir)
	rd := bufio.NewReader(os.Stdin)
	days, count, user := 30, 1, ""
	outPath := filepath.Join(exeDir(), "keys.txt")
	if askMode {
		ask := func(prompt, def string) string {
			fmt.Printf("%s [%s]: ", prompt, def)
			line, _ := rd.ReadString('\n')
			line = strings.TrimSpace(line)
			if line == "" {
				return def
			}
			return line
		}
		daysStr := ask("Срок действия (дней)", "30")
		countStr := ask("Сколько ключей", "1")
		user = ask("Покупатель / пометка", "")
		fmt.Sscanf(daysStr, "%d", &days)
		fmt.Sscanf(countStr, "%d", &count)
		if days < 1 {
			days = 30
		}
		if count < 1 {
			count = 1
		}
		outPath = ask("Файл для сохранения", outPath)
	}
	priv, pub := mustReadKeys(keysDir)
	var sb strings.Builder
	sb.WriteString("# Покупатель: " + user + " | " + time.Now().Format("02.01.2006 15:04") + " | " + fmt.Sprintf("%d дн.", days) + "\n")
	fmt.Println("\n--- Ключи ---")
	firstKey := ""
	for i := 0; i < count; i++ {
		k, exp, id := makeKey(priv, days)
		if _, _, err := verifyKey(pub, k); err != nil {
			fail("самопроверка: %v", err)
		}
		if i == 0 {
			firstKey = k
		}
		line := fmt.Sprintf("%s\n  до %s, ID %s\n", k, exp.Format("02.01.2006 15:04"), id)
		fmt.Print(line)
		sb.WriteString(line)
	}
	err := saveKeys(outPath, sb.String())
	if err != nil {
		fmt.Println("Не удалось записать", outPath, ":", err)
		alt := filepath.Join(desktopDir(), "keys.txt")
		if e2 := saveKeys(alt, sb.String()); e2 != nil {
			fail("запись ключей не удалась ни в %s (%v), ни в %s (%v)", outPath, err, alt, e2)
		}
		outPath = alt
		err = nil
		fmt.Println("Ключи сохранены в запасной файл:", alt)
	}
	st, serr := os.Stat(outPath)
	if serr != nil || st.Size() == 0 {
		fail("файл %s пуст — ключи не записались", outPath)
	}
	content, _ := os.ReadFile(outPath)
	if !strings.Contains(string(content), firstKey) {
		fail("проверка записи: ключ не найден в %s", outPath)
	}
	fmt.Println("\nСохранено в", outPath, "("+strconv.FormatInt(st.Size(), 10)+" байт)")
	if copyToClipboard(firstKey) {
		fmt.Println("Ключ скопирован в буфер обмена — в лаунчере нажмите «ВСТАВИТЬ (Ctrl+V)».")
	}
	fmt.Println("Открываю keys.txt в Блокноте...")
	_ = exec.Command("notepad.exe", outPath).Start()
	fmt.Print("\nНажмите Enter, чтобы выйти...")
	_, _ = rd.ReadString('\n')
}

func printHelp() {
	fmt.Println(`Мухосранск клиент — keygen (генератор ключей активации)

Использование:
  keygen init [--keys DIR] [--force]          создать пару ключей Ed25519 (private.key/public.key)
  keygen gen  --days 30 [--count 5] [--user "Ваня"] [--keys DIR] [--out keys.txt]
                                              сгенерировать ключи (печатает и дописывает в keys.txt)
  keygen verify <КЛЮЧ> [--keys DIR]           проверить ключ
  keygen                                      быстрый режим: 1 ключ на 30 дней -> keys.txt рядом с exe,
                                              ключ в буфер обмена, файл открывается в Блокноте
  keygen ask                                  то же, но с вопросами (срок, количество, покупатель, файл)

Пример ключа: MUKH-AbCdE-fGhIj-...-QwErT
Приватный ключ (keys/private.key) никому не передавайте; в лаунчер встраивается только public.key.`)
}

func main() {
	if len(os.Args) < 2 {
		interactive(false)
		return
	}
	switch os.Args[1] {
	case "ask", "-i", "--ask":
		interactive(true)
	case "init":
		fs := flag.NewFlagSet("init", flag.ExitOnError)
		keysDir := fs.String("keys", defaultKeysDir(), "папка для ключей")
		force := fs.Bool("force", false, "пересоздать существующие ключи")
		_ = fs.Parse(os.Args[2:])
		cmdInit(*keysDir, *force)
	case "gen":
		cmdGen(os.Args[2:])
	case "verify":
		fs := flag.NewFlagSet("verify", flag.ExitOnError)
		keysDir := fs.String("keys", defaultKeysDir(), "папка с ключами")
		_ = fs.Parse(os.Args[2:])
		args := fs.Args()
		if len(args) < 1 {
			fail("укажите ключ: keygen verify <КЛЮЧ>")
		}
		_, pub := mustReadKeys(*keysDir)
		exp, id, err := verifyKey(pub, strings.Join(args, ""))
		if err != nil {
			fmt.Println("НЕДЕЙСТВИТЕЛЕН:", err)
			os.Exit(1)
		}
		fmt.Printf("Ключ действителен. Срок до %s, ID %s\n", exp.Format("02.01.2006 15:04"), id)
	case "help", "-h", "--help":
		printHelp()
	default:
		printHelp()
	}
}
