# RealLyVisuals Keys — Google Sites + Google Apps Script

Готовая система ключей и админ-панели для Google Sites (без своего сервера).

## 1. Таблица
Создай Google Таблицу, например `RealLyVisuals Keys`, и два листа:

**Keys**
| A | B | C | D | E |
|---|---|---|---|---|
| key | expires | hwid | created | active |
| RLV-XXXX-XXXX-XXXX-XXXX | forever или 2026-12-31 | | 25.12.2026 | TRUE |

**Admins**
| A | B |
|---|---|
| твой-email@gmail.com | секретный-токен-админа |

Токен админа придумай длинный (например, 32 случайных символа) и никому не показывай.

## 2. Apps Script
1. В таблице: `Расширения → Apps Script`.
2. Удали стандартный код и вставь содержимое `Code.gs`.
3. `Развернуть → Новое развёртывание → Веб-приложение`:
   - Запуск от имени: **Я**
   - Доступ: **Все** (для приёма запросов от клиента/сайта)
4. Скопируй URL вида `https://script.google.com/macros/s/.../exec`.

## 3. Проверка API
Открой в браузере:

- Активация/проверка ключа:
  `.../exec?action=validate&key=RLV-XXXX-XXXX-XXXX-XXXX&hwid=TEST-PC`
- Список ключей (админ):
  `.../exec?action=admin&token=ТВОЙ_ТОКЕН&op=list`
- Создать ключ (админ):
  `.../exec?action=admin&token=ТВОЙ_ТОКЕН&op=create&expires=forever`
- Выключить ключ (админ):
  `.../exec?action=admin&token=ТВОЙ_ТОКЕН&op=set_active&key=RLV-...&active=false`

## 4. Google Sites
1. Создай сайт на `sites.google.com`.
2. Добавь страницы «Главная», «Активация», «Админ».
3. На странице «Активация» вставь `Вставка → Встроить → HTML` с простой формой,
   которая отправляет `fetch(URL_APPS_SCRIPT + '?action=validate&key=' + ...)`.
4. На странице «Админ» сделай закрытую страницу (доступ только тебе) и форму
   для операций `list`, `create`, `delete`, `set_active` с токеном.

Важно: это лёгкий учебный бэкенд. Для продакшена добавь ограничение доступа к таблице,
хеширование/ротацию токенов и проверку HWID на стороне клиента.
