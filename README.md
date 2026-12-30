# Мухосранск клиент — лаунчер с лицензией + визуальный клиент для Minecraft 1.21.11 (Fabric)

Лаунчер на Go (один `.exe`, активация по ключам сайта `MUKH-XXXX-XXXX-XXXX-XXXX` с онлайн-проверкой и привязкой к HWID, автодокачивание и самовосстановление) и мод-клиент «Мухосранск» с HUD-модулями, редактором HUD, RGB-палитрой, темами, анимациями, системой скинов и кастомными модулями из jar.

Репозиторий: https://github.com/KillerKC2/mykhosransklauncer

## Что внутри

```
MukhosranskClient/
├─ .github/workflows/build.yml   — CI: Gradle (мод/модули) + Go (лаунчер, установщик, keygen) + GitHub Release
├─ launcher/                     — лаунчер (Go, Win32 GDI, без внешних зависимостей)
│  ├─ main.go                    — точка входа: GUI, --version, --key <КЛЮЧ>, --hwid, --license, --play, --check-update
│  ├─ license.go, online_license.go, pubkey.go — ключи сайта (онлайн, HWID), ключи Ed25519/free (офлайн), license.dat
│  ├─ ui.go, ui_screens.go       — тёмное окно, активация, настройки, проверка обновлений, «ИГРАТЬ» / «БЕЗ КЛИЕНТА»
│  ├─ engine.go, mcmeta.go       — запуск Minecraft/Fabric, принудительное обновление клиента, ванильный режим
│  ├─ repair.go                  — автоочистка дублей модов, диагностика крашей, авторемонт
│  ├─ net.go, config.go          — загрузка с SHA-1/SHA-256, launcher.json
│  └─ assets/                    — логотип, иконка, встроенный mukhosransk.jar
├─ installer/                    — установщик «Мухосранск лаунчер» (MukhosranskLauncher-Setup.exe)
├─ keygen/                       — генератор ключей лицензии (Go)
├─ mod/                          — клиент «Мухосранск» (Fabric 1.21.11, Yarn 1.21.11+build.6)
│  └─ src/main/java/com/realvisuals/   — технический Java-пакет (сохранён для совместимости)
│     ├─ MukhosranskClient.java  — инициализация, правый Shift, HUD-элемент, скины
│     ├─ api/                    — Module, Category, настройки Boolean/Slider/Dropdown/Color + HUD-разметка
│     ├─ core/                   — ModuleManager, ExternalModuleLoader, ConfigManager, SkinManager, Notifications
│     ├─ gui/                    — ClickGuiScreen, SkinsTab, TitleScreenStyle, Theme/ThemeManager
│     ├─ mixin/                  — TitleScreenMixin, PlayerSkinMixin, SkyRenderingMixin, Hitboxes и др.
│     └─ modules/                — встроенные модули (HUD, Visuals, Marks, Utilities, Hack)
├─ module-template/              — шаблон кастомного модуля (Clock с placeHud/hudScale)
├─ google-sites-keys/            — сайт и Apps Script для системы ключей на Google Sites
├─ scripts/make_version_json.py  — генерация version.json (URL + sha256)
└─ UPDATES.md                    — список изменений
```

## Возможности лаунчера

- Активация по ключу сайта (`MUKH-XXXX-XXXX-XXXX-XXXX`, проверка через Apps Script и привязка к HWID); ключ `free` и старые ключи Ed25519 поддерживаются офлайн (`--key`, `--unbind`, `--hwid`, `--license`), срок действия в шапке.
- Выбор ника, ОЗУ, папки игры; кнопки «Папка игры» и «Папка mods».
- **«ИГРАТЬ»** — запуск с визуальным клиентом. Если вышел новый релиз на GitHub — лаунчер принудительно обновляет себя и клиент и перезапускается.
- **«БЕЗ КЛИЕНТА»** — запуск Minecraft без визуального клиента (mukhosransk.jar временно отключается).
- Проверка обновлений по встроенному репозиторию `KillerKC2/mykhosransklauncer`; вкладки со списком изменений в меню нет.
- Автоочистка дублей модов, автоперекачка битых файлов, авторемонт после краша.
- Встроенный `mukhosransk.jar` — установщик самодостаточен; Java 21+ при необходимости докачивается.
- **Админ-ключ**: при активации лаунчер открывается на весь экран и показывает админ-панель управления ключами и одноразовыми ссылками.
- **Поддержка**: игрок пишет сообщение в лаунчере; администратор с админ-ключом видит обращения и отвечает прямо в лаунчере или на сайте, ответ приходит игроку в лаунчер.
- Кнопка обратной связи Telegram: https://t.me/KillerKC2.

## Возможности клиента «Мухосранск»

- Меню открывается **правый Shift**, паника — **F9**.
- HUD-модули, редактор HUD (перетаскивание/масштаб), RGB-палитра, темы, анимации.
- Чит-модули (XRay, Player ESP, HitboxExpand, TriggerBot, Nuker и др.) — в скрытом режиме `.hackmode`.
- **Скины**: вкладка «Скины» — свои PNG 64×64 из `config/mukhosransk/skins`, каталог ников (MC-Heads / Minotar), загрузка по URL; выбранный скин применяется к локальному игроку.
- Кастомное небо из ресурспаков (OptiFine-формат через Nuit + Nuit Interop); свой набор `RealSky-Animated.zip` и `RealSky-SunsetPanorama-1.21.11.zip`.
- Кастомные модули: jar/папки с `module.json` и .java в `config/mukhosransk/modules`.

## Установка и запуск

1. Установщик: `MukhosranskLauncher-Setup.exe` из релиза GitHub или `dist/`.
2. Запусти `MukhosranskLauncher.exe`, введи ключ активации.
3. Нажми **«ИГРАТЬ»** — лаунчер установит Minecraft 1.21.11, Fabric, Fabric API и клиент.
4. Для игры без визуального клиента используй **«БЕЗ КЛИЕНТА»**.

Данные лаунчера: `%APPDATA%\MukhosranskClient\` (`launcher.json`, `license.dat`, `game/`).
Игровая папка по умолчанию: `%APPDATA%\MukhosranskClient\game`.
Конфиг клиента: `config/mukhosransk/config.json`; папка скинов: `config/mukhosransk/skins`.

## CLI лаунчера

- `MukhosranskLauncher.exe --key <КЛЮЧ>` — активировать ключ
- `--unbind` — отвязать ключ
- `--hwid` — показать HWID устройства
- `--license` — проверить сохранённую лицензию
- `--play [--no-wait]` — запуск без GUI (нужна активация)
- `--check-update [репо]` — проверить обновления
- `--search <modrinth|curseforge> <запрос>`, `--install ...`, `--get ...`, `--top` — каталог модов
- `--version`

## Сборка

- Локально мод: `python build_mod.py` (или Gradle: `gradle build`).
- Лаунчер: `cd launcher && go build -trimpath -ldflags "-H=windowsgui -s -w" -o ../dist/MukhosranskLauncher.exe .`
- Установщик: `cd installer && go build -trimpath -ldflags "-H=windowsgui -s -w" -o ../dist/MukhosranskLauncher-Setup.exe .`
- Keygen: `cd keygen && go build -trimpath -ldflags "-s -w" -o ../dist/keygen.exe .`

CI `.github/workflows/build.yml` собирает мод, модули, лаунчер, keygen и установщик, а по тегу `v*` создаёт GitHub Release.

## Ключи и сайт для Google Sites

Готовые файлы в `google-sites-keys/`: `Code.gs` (Apps Script + JSONP), `site.html` (активация и админ-панель), `README.md` (пошаговая инструкция). Публикуй `Code.gs` как веб-приложение, вставь URL в `API_URL` в `site.html`, затем встрой `site.html` на Google Sites через «Встроить → HTML».

Опубликованный сайт: https://sites.google.com/view/mukhosransk-keys — админ-панель создаёт ключи `MUKH-XXXX-XXXX-XXXX-XXXX`, лаунчер проверяет их через тот же Apps Script (`launcher/online_license.go`) и привязывает к HWID.
