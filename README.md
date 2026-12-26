# Мухосранск клиент — лаунчер с лицензией + визуальный клиент для Minecraft 1.21.11 (Fabric)

Лаунчер на Go (один `.exe`, активация по ключам Ed25519, автодокачивание и самовосстановление) и мод-клиент «Мухосранск» с 22 модулями, редактором HUD, RGB-палитрой, темами, анимациями и кастомными модулями из jar. Сборка — через GitHub Actions, релиз публикует `MukhosranskLauncher.exe`, `keygen.exe`, `mukhosransk.jar`, `module-*.jar` и `version.json`.

## Что внутри

```
RealLyVisuals/
├─ .github/workflows/build.yml   — CI: Gradle (мод/модули) + Go (лаунчер, keygen) + GitHub Release
├─ launcher/                     — лаунчер (Go, Win32 GDI, без внешних зависимостей)
│  ├─ main.go                    — точка входа: GUI, --version, --key <КЛЮЧ>, --play, --open-mods
│  ├─ license.go, pubkey.go      — проверка ключей Ed25519, license.dat, встроенный публичный ключ
│  ├─ ui.go                      — тёмное окно, экран активации (ввод/вставка ключа), прогресс, лог
│  ├─ logo.go, assets/           — встроенные логотип (PNG) и иконка (ICO), отрисовка в шапке, иконка окна/exe
│  ├─ engine.go, mcmeta.go       — скачивание Minecraft/Fabric/клиента, сборка classpath, запуск
│  ├─ repair.go                  — автоочистка дублей модов, диагностика крашей, авторемонт
│  ├─ net.go, config.go          — загрузка с SHA-1/SHA-256, launcher.json
├─ keygen/                       — генератор ключей лицензии (Go)
├─ mod/                          — клиент «Мухосранск» (Fabric 1.21.11, Yarn 1.21.11+build.6)
│  └─ src/main/java/com/realvisuals/
│     ├─ RealLyVisualsClient.java — инициализация, правый Shift, HUD-элемент
│     ├─ api/                     — Module, Category, настройки Boolean/Slider/Dropdown/Color + HUD-разметка
│     ├─ core/                    — ModuleManager, ExternalModuleLoader, ConfigManager, Notifications
│     ├─ gui/                     — ClickGuiScreen (анимации, RGB-палитра, редактор HUD), TitleScreenStyle (кастомное главное меню), Theme/ThemeManager/ColorUtil
│     ├─ mixin/                   — TitleScreenMixin (главное меню), EntityHitboxDebugRendererMixin (Hitboxes)
│     ├─ render/                  — RenderUtil (скругления, градиенты, pushScale/pop)
│     └─ modules/                 — встроенные модули (22 шт.)
├─ module-template/              — шаблон кастомного модуля (Clock с placeHud/hudScale)
├─ modules-src/                  — свои модули (копия module-template) — CI соберёт автоматически
├─ scripts/make_version_json.py  — генерация version.json (URL + sha256)
├─ scripts/push-to-github.ps1    — быстрый git init + push + тег для сборки на GitHub
└─ dist/                         — локально собранные файлы (в .gitignore; dist/keys — приватный ключ!)
```

## Лаунчер: лицензия по ключам

- Ключ: `MUKH-XXXXX-XXXXX-...` (base64 от payload 13 байт + подпись Ed25519 64 байта). Payload: версия, срок действия (unix-время), ID ключа.
- Лаунчер без действующего ключа показывает **экран активации**: ключ можно вставить (Ctrl+V или кнопка «ВСТАВИТЬ»), проверить подпись и срок; ключ сохраняется в `%APPDATA%\RealLyVisuals\license.dat`. Без ключа кнопка «ИГРАТЬ» не запускает игру. Срок виден в шапке («Лицензия до ДД.ММ.ГГГГ»), клик по пилюле версии открывает экран активации заново.
- CLI: `MukhosranskLauncher.exe --key <КЛЮЧ>` — активировать; `--unbind` — отвязать ключ; `--play [--no-wait]` — запуск без GUI (нужна активация); `--search <modrinth|curseforge> <запрос>`, `--install <modrinth|curseforge> <id/slug> [папка]`, `--get <ссылка|id|slug> [папка]` — установка по ссылке modrinth.com/curseforge.com/прямой .jar или по ID, `--top` — популярные моды Modrinth; `--version`.
- **Настройки** (кнопка «Настройки» в главном окне): никнейм, память, карточка лицензии (статус, срок, ID, путь к `license.dat`), кнопки «Открыть папку игры/mods» и **«ОТВЯЗАТЬ КЛЮЧ»** — удаляет `license.dat` и возвращает экран активации, чтобы ввести другой ключ.
- **Каталог модов** (кнопка «Каталог модов»): при открытии сразу загружается **ТОП Modrinth** — самые скачиваемые Fabric-моды (кнопка «ТОП Modrinth» обновляет список), внизу — до 6 результатов с кнопкой «СКАЧАТЬ». Способы установки:
  - **Поиск по названию** — поле принимает латиницу и кириллицу (русский запрос транслитерируется: «содиум» → `sodium`), Enter или «НАЙТИ»;
  - **По ссылке / ID** — вставьте ссылку (`modrinth.com/mod/…`, `curseforge.com/…/mc-mods/…`, прямой `.jar`) или ID/slug (`sodium`, `AANobbMI`) и нажмите «ССЫЛКА / ID» (Ctrl+V работает и в поле);
  - **Из списка** — клик по строке результата скачивает мод в `mods`.
  - Источник (слева) переключает Modrinth ⇄ CurseForge: **Modrinth** — официальный API `api.modrinth.com` (поиск, топ, установка последней Fabric-версии с проверкой SHA-1); **CurseForge** — slug/ссылка проекта через публичный `api.cfwidget.com` и зеркала forgecdn (без API-ключа; работает в РФ). Статус операции показывается рядом с кнопками.
- **Публичный ключ** встроен в `launcher/pubkey.go` (`SXnF1x/...`), **приватный** — в `dist/keys/private.key` (у владельца; в git не попадает: `dist/`, `keys.txt`, `keygen/keys/` в `.gitignore`).
- **Логотип и иконки лаунчера**: `launcher/assets/logo.png` встроен через `go:embed` и рисуется в шапке каждого экрана (`logo.go`: DIB + `AlphaBlend`), `launcher/assets/logo.ico` (16–256 px) грузится как иконка окна (`LoadImageW` → `wndClassEx.hIcon/hIconSm`) и вшит в `MukhosranskLauncher.exe` ресурсом (`rsrc_windows_amd64.syso`).

### Keygen — приложение для генерации ключей

`dist\keygen.exe` (исходник — `keygen/main.go`, Go, без зависимостей):

```text
keygen.exe                                  — интерактивный режим (удобно двойным кликом)
keygen.exe init [--keys DIR] [--force]      — создать пару ключей (private.key / public.key)
keygen.exe gen --days 30 --count 5 --user "Ваня" [--out keys.txt]
                                            — выпустить ключи: печатает и пишет в keys.txt
keygen.exe verify <КЛЮЧ>                    — проверить ключ
```

Ключи ищутся в `keys\` рядом с `keygen.exe`. Если пересоздали пару (`init --force`) — впишите новый публичный ключ в `launcher/pubkey.go` и пересоберите лаунчер (или `-ldflags "-X main.licensePublicKey=<base64>"`). Приватный ключ никому не передавайте: он позволяет выпускать ключи.

## Автодокачивание и самовосстановление

Перед запуском: проверка SHA-1 клиента/библиотек/нативов (битые перекачиваются), чистая распаковка x64-нативов, проверка SHA-256 `mukhosransk.jar` и кастомных модулей, Fabric API с Modrinth, очистка дублей модов в `mods-disabled/` (приоритет у `mukhosransk.jar` и более новой версии).

Если игра упала (код ≠ 0): анализ `logs/latest.log` → авторемонт (ошибки нативов LWJGL: чистка `natives/`, `.fabric`, перекачка; битые jar; крашнувшийся сторонний мод `provided by '<modid>'` → в `mods-disabled/`; дубли) и один автоперезапуск. Всё пишется в лог лаунчера строками «Автоисправление: …».

## Клиент «Мухосранск»: 22 модуля

| Категория | Модули |
|---|---|
| HUD | Watermark («Мухосранск»), ArrayList, Keystrokes, Notifications, Clock, PotionHUD, ArmorHUD, TargetHUD, FPS Graph, Memory, Compass |
| Visuals | Crosshair (скрывает ванильный), Fullbright, FOV, Hitboxes |
| Marks | Cooldowns, Event, PlayerTracker |
| Utilities | Coordinates, FPS / Ping, ItemCounter, **Макс оптимизация** |

- **Макс оптимизация** (`maxopt`) — реально меняет настройки игры и восстанавливает их при выключении: дальность прорисовки 2–16, дальность симуляции 5–12, лимит FPS, частицы (Все/Меньше/Минимум), графика (Быстрая/Красивая), облака, тени сущностей, виньетка, дистанция сущностей 0.5–1.0x.
- **Fullbright** — ванильный `SimpleOption.setValue` обрезает гамму до 1.0, поэтому модуль выставляет поле `SimpleOption.value` напрямую (через рефлексию, без привязки к имени поля) и возвращает исходное значение при выключении. Слайдер Gamma: 2.0–15.0.
- **Hitboxes** — меняет **оригинальные хитбоксы Minecraft (F3 + B)** через Mixin в `EntityHitboxDebugRenderer.drawHitbox` (remap=false, intermediary-цели): цвет (RGB-палитра), толщина линий 1–6, расширение рамки, точка центра и её размер, фильтр «Игроки/Мобы». Включается только когда включён ванильный F3+B; выключил модуль — хитбоксы снова стандартные.
- **RGB-палитра для каждой функции**: у каждого модуля есть настройка цвета (`accent`/`color`/`keyColor`). Клик по свотчу открывает палитру: **кольцо тона (кружок)**, квадрат насыщенности/яркости, ползунки R/G/B 0–255, HEX, кнопка «Готово». Значения сохраняются в `config/realvisuals/config.json`.
- **Анимации**: плавное масштабирование окна при открытии, плавные hover-эффекты сайдбара/карточек/кнопок, анимированные тумблеры, плавное раскрытие настроек с обрезкой, бегущий градиент-акцент в шапке окна, выезжающие уведомления.
- **Редактор HUD**: правый Shift → «HUD-редактор»: тянуть — двигать, колесо/уголок ◢ — размер 50–250%, ПКМ — сброс, ESC — выход; сохраняется в конфиге. Работает и для кастомных модулей (`placeHud`, `hudScale`, `RenderUtil.pushScale/pop`).
- **Темы**: меню → Configs → «Тема интерфейса» (Orange, Violet, Cyan, Crimson, Midnight, Mono), сохраняются в конфиге.
- **Главное меню (TitleScreen)** — полностью заменено на кастомное (`mixin/TitleScreenMixin` + `gui/TitleScreenStyle`): ночной блоковый фон `title_bg.png`, верхняя неоновая панель с четырьмя кнопками (Одиночная игра, Сетевая игра, Настройки..., Выйти из игры — с иконками и подписями), центральная рамка с логотипом `logo.png` и жёлтый сплэш «Loved by millions!». Ванильные кнопки/логотип не создаются, клики обрабатываются в `TitleScreenStyle.mouseClicked` (открытие `SelectWorldScreen`, `MultiplayerScreen`/`MultiplayerWarningScreen`, `OptionsScreen`, выход из игры).
- **Логотип** (киберпанк-«М», `assets/realvisuals/textures/gui/logo.png`) показывается в главном меню, в шапке меню Right Shift (`ClickGuiScreen.drawSidebar`) и в шапке лаунчера; иконка окна и exe лаунчера — `launcher/assets/logo.ico`.

## Кастомные модули (реально рабочие)

Клиент сканирует `config/realvisuals/modules/*.jar` (внутри игровой папки). В jar: `module.json` (`id`, `name`, `version`, `author`, `entry`) и класс-наследник `com.realvisuals.api.Module`. Шаблон — `module-template` (часы Clock). Чтобы добавить свой: скопируйте `module-template` в `modules-src/<имя>/`, переименуйте класс/`id`/`entry`, запушьте — CI соберёт `module-<имя>.jar` и добавит в `version.json`, лаунчер сам скачает его в `config/realvisuals/modules/`.

## Свои моды

Игровая папка лаунчера — `%APPDATA%\RealLyVisuals\game`, папка `mods` для ваших Fabric-модов 1.21.11 (лаунчер кладёт туда только `mukhosransk.jar` и `fabric-api.jar`, остальное не трогает, дубли переносит в `mods-disabled/`). Кнопки «Папка игры» / «Папка mods» в лаунчере.

## Сборка через GitHub

```powershell
# 1. Создайте пустой репозиторий на GitHub и поменяйте defaultRepo в launcher/config.go
# 2. Из папки RealLyVisuals:
.\scripts\push-to-github.ps1 -RepoUrl https://github.com/ваш-ник/RealLyVisuals.git -Tag v2.0.0
```

Workflow `.github/workflows/build.yml` соберёт `mukhosransk.jar`, `module-example-clock.jar`, `MukhosranskLauncher.exe`, `keygen.exe`, сгенерирует `version.json` (URL + sha256) и создаст Release. Лаунчер сам подтянет обновления клиента и модулей. **Не коммитьте `dist/keys/private.key`** — приватный ключ должен быть только у вас (если храните вне git — сохраните его в надёжном месте).

## Настройки лаунчера

`%APPDATA%\RealLyVisuals\launcher.json`: `nickname`, `gameDir`, `ramMb`, `repo`, `manifestUrl`, `javaPath`, `mcVersion`.

Требования: Windows 10/11 x64 и Java 21+ (ищется в `JAVA_HOME`, `PATH`, `Program Files\Java`, Adoptium, Microsoft JDK; путь можно задать в `javaPath`).

## Локальная сборка

- Мод/модули: `gradle build` (Gradle 9.2.1, JDK 21) → `mod/build/libs/mukhosransk-<ver>.jar`, `module-template/build/libs/module-example-clock-<ver>.jar`.
- Лаунчер: `cd launcher && go build -trimpath -ldflags "-H=windowsgui -s -w" -o ../dist/MukhosranskLauncher.exe .`
- Keygen: `cd keygen && go build -trimpath -ldflags "-s -w" -o ../dist/keygen.exe .`
- В `dist/` уже лежат локально собранные `MukhosranskLauncher.exe`, `keygen.exe`, `mukhosransk-2.0.0.jar`, `module-example-clock-1.0.0.jar`, `keys/`.

## Заметки

- Скоуп клиента — визуальные/HUD-модули (Hitboxes — только отрисовка рамок); читов, меняющих игровую логику против правил серверов, нет.
- Проверено локально: сборка jar и remap, запуск Minecraft 1.21.11 с набором модов пользователя (Sodium, Lithium, C2ME и др.), в логе `[Мухосранск клиент] Клиент загружен: 22 модулей`; keygen gen/verify, активация `--key`, отказ неверному ключу.


## Установщик

- Сборка: `cd installer; go build -trimpath -ldflags "-H=windowsgui -s -w" -o ..\dist\MukhosranskLauncher-Setup.exe .`
- Готовый установщик: `dist\MukhosranskLauncher-Setup.exe` — ставит «Мухосранск лаунчер» в `%LOCALAPPDATA%\Programs\Mukhosransk Launcher`, создаёт ярлыки и запись удаления в реестре.
