package main

import (
	"encoding/json"
	"fmt"
	"net/url"
	"path/filepath"
	"strconv"
	"strings"
	"unicode"
)

// modEntry — результат поиска в каталоге модов (Modrinth или CurseForge).
type modEntry struct {
	Source      int    // 0 = Modrinth, 1 = CurseForge
	ID          string // Modrinth project id/slug; CurseForge slug
	Title       string
	Author      string
	Description string
	Downloads   int64
	VersionInfo string
	// CurseForge: файл для скачивания с forgecdn
	CFName string
	CFID   int64
}

const (
	sourceModrinth   = 0
	sourceCurseForge = 1
)

func sourceName(s int) string {
	if s == sourceCurseForge {
		return "CurseForge"
	}
	return "Modrinth"
}

func parseModrinthHits(data []byte) ([]modEntry, error) {
	var resp struct {
		Hits []struct {
			ProjectID     string `json:"project_id"`
			Slug          string `json:"slug"`
			Title         string `json:"title"`
			Description   string `json:"description"`
			Author        string `json:"author"`
			Downloads     int64  `json:"downloads"`
			LatestVersion string `json:"latest_version"`
		} `json:"hits"`
	}
	if err := json.Unmarshal(data, &resp); err != nil {
		return nil, fmt.Errorf("Modrinth: ответ не разобран: %w", err)
	}
	out := make([]modEntry, 0, len(resp.Hits))
	for _, h := range resp.Hits {
		id := h.ProjectID
		if id == "" {
			id = h.Slug
		}
		out = append(out, modEntry{
			Source:      sourceModrinth,
			ID:          id,
			Title:       h.Title,
			Author:      h.Author,
			Description: h.Description,
			Downloads:   h.Downloads,
			VersionInfo: h.LatestVersion,
		})
	}
	return out, nil
}

func modrinthFacets(mcVersion string) string {
	return url.QueryEscape(fmt.Sprintf(`[["project_type:mod"],["versions:%s"],["categories:fabric"]]`, mcVersion))
}

// searchModrinth ищет Fabric-моды для нужной версии MC через официальный API Modrinth.
func searchModrinth(query, mcVersion string, limit int) ([]modEntry, error) {
	if limit <= 0 {
		limit = 6
	}
	u := "https://api.modrinth.com/v2/search?query=" + url.QueryEscape(query) +
		"&limit=" + strconv.Itoa(limit) + "&index=relevance" +
		"&facets=" + modrinthFacets(mcVersion)
	data, err := httpGetBytes(u)
	if err != nil {
		return nil, fmt.Errorf("Modrinth: %w", err)
	}
	return parseModrinthHits(data)
}

// topModrinth — самые скачиваемые Fabric-моды для версии MC (без поискового запроса).
func topModrinth(mcVersion string, limit int) ([]modEntry, error) {
	if limit <= 0 {
		limit = 6
	}
	u := "https://api.modrinth.com/v2/search?limit=" + strconv.Itoa(limit) + "&index=downloads" +
		"&facets=" + modrinthFacets(mcVersion)
	data, err := httpGetBytes(u)
	if err != nil {
		return nil, fmt.Errorf("Modrinth: %w", err)
	}
	return parseModrinthHits(data)
}

func hasCyrillic(s string) bool {
	for _, r := range s {
		if r >= 0x0400 && r <= 0x04FF {
			return true
		}
	}
	return false
}

var ruTranslit = map[rune]string{
	'а': "a", 'б': "b", 'в': "v", 'г': "g", 'д': "d", 'е': "e", 'ё': "e",
	'ж': "zh", 'з': "z", 'и': "i", 'й': "y", 'к': "k", 'л': "l", 'м': "m",
	'н': "n", 'о': "o", 'п': "p", 'р': "r", 'с': "s", 'т': "t", 'у': "u",
	'ф': "f", 'х': "kh", 'ц': "ts", 'ч': "ch", 'ш': "sh", 'щ': "shch",
	'ъ': "", 'ы': "y", 'ь': "", 'э': "e", 'ю': "yu", 'я': "ya",
}

// translitRu переводит русский запрос в латиницу: «содиум» → «sodium».
func translitRu(s string) string {
	var b strings.Builder
	for _, r := range s {
		lr := unicode.ToLower(r)
		if v, ok := ruTranslit[lr]; ok {
			b.WriteString(v)
		} else if r >= 0x0400 && r <= 0x04FF {
			// прочие кириллические символы пропускаем
		} else {
			b.WriteRune(r)
		}
	}
	return b.String()
}

func slugAfter(s, marker string) string {
	i := strings.Index(s, marker)
	if i < 0 {
		return ""
	}
	rest := strings.TrimLeft(s[i+len(marker):], "/")
	if j := strings.IndexAny(rest, "/?#"); j >= 0 {
		rest = rest[:j]
	}
	return rest
}

func isJarURL(rawURL string) bool {
	u, err := url.Parse(rawURL)
	if err != nil {
		return false
	}
	return strings.HasSuffix(strings.ToLower(u.Path), ".jar")
}

func installJarFromURL(rawURL, dir string) (string, error) {
	u, err := url.Parse(rawURL)
	if err != nil {
		return "", err
	}
	name := filepath.Base(u.Path)
	if name == "" || name == "." || !strings.HasSuffix(strings.ToLower(name), ".jar") {
		return "", fmt.Errorf("ссылка должна указывать на файл .jar")
	}
	dest := filepath.Join(dir, name)
	if err := downloadFile(rawURL, dest, "", ""); err != nil {
		return "", fmt.Errorf("скачивание %s: %w", name, err)
	}
	return name, nil
}

// installFromRef скачивает мод по ссылке (modrinth.com/mod/…, curseforge.com/…/mc-mods/…, прямой .jar)
// или по ID/slug (sodium, AANobbMI). Киррилица транслитерируется.
func installFromRef(input, mcVersion, dir string, preferSource int) (string, error) {
	ref := strings.TrimSpace(input)
	if ref == "" {
		return "", fmt.Errorf("пустая строка: вставьте ссылку или ID мода")
	}
	if hasCyrillic(ref) {
		ref = strings.TrimSpace(translitRu(ref))
	}
	low := strings.ToLower(ref)
	if strings.HasPrefix(low, "http://") || strings.HasPrefix(low, "https://") {
		switch {
		case strings.Contains(low, "modrinth.com/mod/") || strings.Contains(low, "modrinth.com/project/"):
			slug := slugAfter(low, "modrinth.com/mod/")
			if slug == "" {
				slug = slugAfter(low, "modrinth.com/project/")
			}
			if slug == "" {
				return "", fmt.Errorf("не удалось разобрать ссылку Modrinth: %s", ref)
			}
			return installModrinth(slug, mcVersion, dir)
		case strings.Contains(low, "curseforge.com") && strings.Contains(low, "/mc-mods/"):
			slug := slugAfter(low, "/mc-mods/")
			if slug == "" {
				return "", fmt.Errorf("не удалось разобрать ссылку CurseForge: %s", ref)
			}
			list, err := searchCurseForge(slug, mcVersion, 1)
			if err != nil {
				return "", err
			}
			if len(list) == 0 {
				return "", fmt.Errorf("CurseForge: проект «%s» не найден", slug)
			}
			return installCurseForge(list[0], dir)
		case isJarURL(low):
			return installJarFromURL(ref, dir)
		default:
			return "", fmt.Errorf("ссылка не распознана: поддерживаются modrinth.com/mod/…, curseforge.com/…/mc-mods/… и прямые ссылки на .jar")
		}
	}
	if strings.ContainsAny(ref, " \t") {
		return "", fmt.Errorf("нужна ссылка или ID (одно слово, например sodium): запрос с пробелами используйте через «НАЙТИ»")
	}
	if strings.HasSuffix(strings.ToLower(ref), ".jar") {
		return "", fmt.Errorf("укажите полную ссылку на файл (https://…/file.jar)")
	}
	tryCurse := func() (string, error) {
		list, err := searchCurseForge(ref, mcVersion, 1)
		if err != nil {
			return "", err
		}
		if len(list) == 0 {
			return "", fmt.Errorf("не найден")
		}
		return installCurseForge(list[0], dir)
	}
	tryModrinth := func() (string, error) {
		return installModrinth(ref, mcVersion, dir)
	}
	var firstErr error
	if preferSource == sourceCurseForge {
		if name, err := tryCurse(); err == nil {
			return name, nil
		} else {
			firstErr = err
		}
		if name, err := tryModrinth(); err == nil {
			return name, nil
		}
	} else {
		if name, err := tryModrinth(); err == nil {
			return name, nil
		} else {
			firstErr = err
		}
		if name, err := tryCurse(); err == nil {
			return name, nil
		}
	}
	return "", fmt.Errorf("мод «%s» не найден ни на Modrinth, ни на CurseForge (%v)", ref, firstErr)
}

// installModrinth скачивает последнюю Fabric-версию мода для mcVersion в dir (с проверкой SHA-1).
func installModrinth(id, mcVersion, dir string) (string, error) {
	u := fmt.Sprintf("https://api.modrinth.com/v2/project/%s/version?loaders=%%5B%%22fabric%%22%%5D&game_versions=%%5B%%22%s%%22%%5D",
		url.PathEscape(id), url.QueryEscape(mcVersion))
	data, err := httpGetBytes(u)
	if err != nil {
		return "", fmt.Errorf("Modrinth: %w", err)
	}
	var vers []struct {
		VersionNumber string `json:"version_number"`
		Files         []struct {
			URL      string            `json:"url"`
			Filename string            `json:"filename"`
			Hashes   map[string]string `json:"hashes"`
		} `json:"files"`
	}
	if err := json.Unmarshal(data, &vers); err != nil {
		return "", fmt.Errorf("Modrinth: ответ не разобран: %w", err)
	}
	if len(vers) == 0 || len(vers[0].Files) == 0 {
		return "", fmt.Errorf("Modrinth: нет файла для Fabric %s", mcVersion)
	}
	f := vers[0].Files[0]
	name := filepath.Base(f.Filename)
	if name == "" || name == "." {
		name = id + ".jar"
	}
	dest := filepath.Join(dir, name)
	if err := downloadFile(f.URL, dest, f.Hashes["sha1"], "sha1"); err != nil {
		return "", fmt.Errorf("Modrinth: скачивание %s: %w", name, err)
	}
	return name, nil
}

func cfwidgetSlug(query string) string {
	s := strings.ToLower(strings.TrimSpace(query))
	s = strings.TrimPrefix(s, "https://www.curseforge.com/minecraft/mc-mods/")
	s = strings.ReplaceAll(s, "/", "")
	s = strings.ReplaceAll(s, " ", "-")
	return s
}

// searchCurseForge ищет проект CurseForge через публичный API cfwidget (без ключа):
// запрос трактуется как slug или ссылка на проект; фильтр по версии MC.
func searchCurseForge(query, mcVersion string, limit int) ([]modEntry, error) {
	slug := cfwidgetSlug(query)
	if slug == "" {
		return nil, fmt.Errorf("CurseForge: укажите slug мода (например sodium, iris, jei)")
	}
	u := "https://api.cfwidget.com/minecraft/mc-mods/" + url.PathEscape(slug) + "?version=" + url.QueryEscape(mcVersion)
	data, err := httpGetBytes(u)
	if err != nil {
		return nil, fmt.Errorf("CurseForge (cfwidget): проект «%s» не найден для %s", slug, mcVersion)
	}
	var j struct {
		ID      int64  `json:"id"`
		Title   string `json:"title"`
		Summary string `json:"summary"`
		// cfwidget отдаёт downloads объектом {"monthly":N,"total":N}
		Downloads struct {
			Total   int64 `json:"total"`
			Monthly int64 `json:"monthly"`
		} `json:"downloads"`
		Download struct {
			ID        int64    `json:"id"`
			Name      string   `json:"name"`
			Display   string   `json:"display"`
			Version   string   `json:"version"`
			Downloads int64    `json:"downloads"`
			Versions  []string `json:"versions"`
		} `json:"download"`
	}
	if err := json.Unmarshal(data, &j); err != nil {
		return nil, fmt.Errorf("CurseForge: ответ не разобран: %w", err)
	}
	e := modEntry{
		Source:      sourceCurseForge,
		ID:          slug,
		Title:       j.Title,
		Author:      "CurseForge",
		Description: j.Summary,
		Downloads:   j.Downloads.Total,
		VersionInfo: j.Download.Display,
		CFName:      j.Download.Name,
		CFID:        j.Download.ID,
	}
	if e.Title == "" {
		e.Title = slug
	}
	return []modEntry{e}, nil
}

// forgeCDNURLs — прямые ссылки на файл CurseForge по id файла (стандартная схема forgecdn: 10124966 -> 1012/4966).
func forgeCDNURLs(fileID int64, name string) []string {
	hi := fileID / 1000
	lo := fileID % 1000
	esc := url.PathEscape(name)
	return []string{
		fmt.Sprintf("https://mediafilez.forgecdn.net/files/%d/%03d/%s", hi, lo, esc),
		fmt.Sprintf("https://edge.forgecdn.net/files/%d/%03d/%s", hi, lo, esc),
		fmt.Sprintf("https://media.forgecdn.net/files/%d/%03d/%s", hi, lo, esc),
	}
}

// installCurseForge скачивает файл мода CurseForge (через зеркала forgecdn) в dir.
func installCurseForge(e modEntry, dir string) (string, error) {
	if e.CFName == "" || e.CFID == 0 {
		return "", fmt.Errorf("CurseForge: для «%s» нет файла под выбранную версию Minecraft", e.Title)
	}
	name := filepath.Base(e.CFName)
	dest := filepath.Join(dir, name)
	var lastErr error
	for _, link := range forgeCDNURLs(e.CFID, name) {
		if err := downloadFile(link, dest, "", ""); err == nil {
			return name, nil
		} else {
			lastErr = err
		}
	}
	return "", fmt.Errorf("CurseForge: CDN недоступен (%v) — попробуйте источник Modrinth", lastErr)
}

// installModEntry устанавливает выбранный из каталога мод в dir.
func installModEntry(e modEntry, mcVersion, dir string) (string, error) {
	if e.Source == sourceCurseForge {
		return installCurseForge(e, dir)
	}
	return installModrinth(e.ID, mcVersion, dir)
}
