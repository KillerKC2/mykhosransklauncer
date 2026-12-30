package main

import (
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strconv"
	"strings"
	"time"
)

// adminKey — строка листа Keys в представлении лаунчера.
type adminKey struct {
	Key     string
	Expires string
	HWID    string
	Created string
	Active  bool
	Role    string
}

type supportMsg struct {
	ID        string `json:"id"`
	CreatedMS int64  `json:"created_ms"`
	Sender    string `json:"sender"`
	Author    string `json:"author"`
	Text      string `json:"text"`
}

type supportTicket struct {
	Ticket    string `json:"ticket"`
	Nick      string `json:"nick"`
	HWID      string `json:"hwid"`
	Last      string `json:"last"`
	UpdatedMS int64  `json:"updated_ms"`
	Unread    int    `json:"unread"`
	Total     int    `json:"total"`
}

type adminKeyRow struct {
	Key     string
	Expires string
	HWID    string
	Role    string
	Active  bool
}

func apiStr(v any) string {
	switch t := v.(type) {
	case string:
		return t
	case bool:
		if t {
			return "true"
		}
		return "false"
	case float64:
		if t == float64(int64(t)) {
			return strconv.FormatInt(int64(t), 10)
		}
		return strconv.FormatFloat(t, 'f', -1, 64)
	case nil:
		return ""
	default:
		return fmt.Sprint(t)
	}
}

func apiBool(v any) bool {
	if b, ok := v.(bool); ok {
		return b
	}
	s := strings.ToLower(strings.TrimSpace(apiStr(v)))
	return s == "true" || s == "1" || s == "yes"
}

func apiInt64(v any) int64 {
	switch t := v.(type) {
	case float64:
		return int64(t)
	case int64:
		return t
	case string:
		n, _ := strconv.ParseInt(strings.TrimSpace(t), 10, 64)
		return n
	default:
		return 0
	}
}

func apiErrorText(code string) string {
	c := strings.ToLower(strings.TrimSpace(code))
	switch c {
	case "no_text":
		return "пустое сообщение"
	case "no_hwid":
		return "не определён HWID"
	case "no_ticket":
		return "не выбран тикет"
	case "not_found":
		return "не найдено"
	case "unknown_op":
		return "неизвестная операция"
	case "forbidden":
		return "нет доступа (нужен админ-ключ)"
	default:
		return onlineErrorText(c)
	}
}

func apiGet(params url.Values) (map[string]any, error) {
	endpoint := licenseAPIURL + "?" + params.Encode()
	client := &http.Client{Timeout: 15 * time.Second}
	req, err := http.NewRequest(http.MethodGet, endpoint, nil)
	if err != nil {
		return nil, err
	}
	req.Header.Set("User-Agent", "MukhosranskLauncher/"+launcherVersion)
	resp, err := client.Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	body, err := io.ReadAll(io.LimitReader(resp.Body, 512<<10))
	if err != nil {
		return nil, err
	}
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		return nil, fmt.Errorf("HTTP %d", resp.StatusCode)
	}
	txt := strings.TrimSpace(strings.TrimPrefix(string(body), "\ufeff"))
	if txt == "" || strings.HasPrefix(txt, "<") {
		return nil, errors.New("некорректный ответ сервера ключей")
	}
	var out map[string]any
	if err := json.Unmarshal([]byte(txt), &out); err != nil {
		return nil, err
	}
	if !apiBool(out["ok"]) {
		code := apiStr(out["error"])
		if code == "" {
			code = "server_error"
		}
		return nil, errors.New(apiErrorText(code))
	}
	return out, nil
}

func apiAdminCall(token, op string, extra url.Values) (map[string]any, error) {
	q := url.Values{}
	q.Set("action", "admin")
	q.Set("token", strings.TrimSpace(token))
	q.Set("hwid", machineHWID())
	q.Set("op", op)
	for k, vs := range extra {
		for _, v := range vs {
			q.Set(k, v)
		}
	}
	return apiGet(q)
}

func parseAdminKeys(out map[string]any) []adminKey {
	var res []adminKey
	raw, _ := out["keys"].([]any)
	for _, item := range raw {
		row, ok := item.([]any)
		if !ok || len(row) < 1 {
			continue
		}
		get := func(i int) any {
			if i < len(row) {
				return row[i]
			}
			return nil
		}
		k := adminKey{
			Key:     strings.TrimSpace(apiStr(get(0))),
			Expires: strings.TrimSpace(apiStr(get(1))),
			HWID:    strings.TrimSpace(apiStr(get(2))),
			Created: strings.TrimSpace(apiStr(get(3))),
			Active:  true,
			Role:    normalizeRole(apiStr(get(5))),
		}
		if len(row) > 4 {
			k.Active = apiBool(get(4))
		}
		if k.Key != "" {
			res = append(res, k)
		}
	}
	return res
}

func apiAdminList(token string) ([]adminKey, error) {
	out, err := apiAdminCall(token, "list", nil)
	if err != nil {
		return nil, err
	}
	return parseAdminKeys(out), nil
}

func apiAdminCreate(token, expires, role string) (string, error) {
	q := url.Values{}
	q.Set("expires", expires)
	q.Set("role", role)
	out, err := apiAdminCall(token, "create", q)
	if err != nil {
		return "", err
	}
	return apiStr(out["key"]), nil
}

func apiAdminSetRole(token, key, role string) error {
	q := url.Values{}
	q.Set("key", key)
	q.Set("role", role)
	_, err := apiAdminCall(token, "set_role", q)
	return err
}

func apiAdminSetActive(token, key string, active bool) error {
	q := url.Values{}
	q.Set("key", key)
	if active {
		q.Set("active", "true")
	} else {
		q.Set("active", "false")
	}
	_, err := apiAdminCall(token, "set_active", q)
	return err
}

func apiAdminDelete(token, key string) error {
	q := url.Values{}
	q.Set("key", key)
	_, err := apiAdminCall(token, "delete", q)
	return err
}

func apiAdminInvite(token string, minutes int) (string, string, error) {
	q := url.Values{}
	q.Set("minutes", strconv.Itoa(minutes))
	out, err := apiAdminCall(token, "invite_create", q)
	if err != nil {
		return "", "", err
	}
	return apiStr(out["url"]), apiStr(out["expires"]), nil
}

func parseSupportMessages(out map[string]any) []supportMsg {
	var res []supportMsg
	raw, _ := out["messages"].([]any)
	for _, item := range raw {
		m, ok := item.(map[string]any)
		if !ok {
			continue
		}
		res = append(res, supportMsg{
			ID:        apiStr(m["id"]),
			CreatedMS: apiInt64(m["created_ms"]),
			Sender:    apiStr(m["sender"]),
			Author:    apiStr(m["author"]),
			Text:      apiStr(m["text"]),
		})
	}
	return res
}

func apiSupportSend(hwid, nick, text string) (string, []supportMsg, error) {
	q := url.Values{}
	q.Set("action", "support_send")
	q.Set("hwid", hwid)
	q.Set("nick", nick)
	q.Set("text", text)
	out, err := apiGet(q)
	if err != nil {
		return "", nil, err
	}
	return apiStr(out["ticket"]), parseSupportMessages(out), nil
}

func apiSupportPull(hwid string) (string, []supportMsg, error) {
	q := url.Values{}
	q.Set("action", "support_pull")
	q.Set("hwid", hwid)
	out, err := apiGet(q)
	if err != nil {
		return "", nil, err
	}
	return apiStr(out["ticket"]), parseSupportMessages(out), nil
}

func apiAdminSupportList(token string) ([]supportTicket, error) {
	out, err := apiAdminCall(token, "support_list", nil)
	if err != nil {
		return nil, err
	}
	var res []supportTicket
	raw, _ := out["tickets"].([]any)
	for _, item := range raw {
		m, ok := item.(map[string]any)
		if !ok {
			continue
		}
		res = append(res, supportTicket{
			Ticket:    apiStr(m["ticket"]),
			Nick:      apiStr(m["nick"]),
			HWID:      apiStr(m["hwid"]),
			Last:      apiStr(m["last"]),
			UpdatedMS: apiInt64(m["updated_ms"]),
			Unread:    int(apiInt64(m["unread"])),
			Total:     int(apiInt64(m["total"])),
		})
	}
	return res, nil
}

func apiAdminSupportMessages(token, ticket string) ([]supportMsg, string, error) {
	q := url.Values{}
	q.Set("ticket", ticket)
	out, err := apiAdminCall(token, "support_messages", q)
	if err != nil {
		return nil, "", err
	}
	return parseSupportMessages(out), apiStr(out["nick"]), nil
}

func apiAdminSupportReply(token, ticket, text string) error {
	q := url.Values{}
	q.Set("ticket", ticket)
	q.Set("text", text)
	_, err := apiAdminCall(token, "support_reply", q)
	return err
}
