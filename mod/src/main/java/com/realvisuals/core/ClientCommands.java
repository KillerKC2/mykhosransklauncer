package com.realvisuals.core;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.DropdownSetting;
import com.realvisuals.api.setting.Setting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.gui.ClickGuiScreen;
import com.realvisuals.gui.HackFx;
import com.realvisuals.gui.ThemeManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.util.List;
import java.util.Locale;

/**
 * Клиентские команды в чате и в консоли меню.
 * Управление клиентом без меню: модули, настройки, темы, косметика, язык, конфиги, ИИ.
 */
public final class ClientCommands {
    private ClientCommands() {
    }

    /** @return true — команда обработана локально и в чат серверу не отправляется */
    public static boolean handle(String raw) {
        if (raw == null) return false;
        String text = raw.trim();
        if (text.length() < 2 || text.charAt(0) != '.') return false;
        String[] parts = text.substring(1).split("\\s+", 2);
        String cmd = parts[0].toLowerCase(Locale.ROOT);
        String rest = parts.length > 1 ? parts[1].trim() : "";
        switch (cmd) {
            case "adminmode" -> {
                if (!LicenseRole.isDeveloper()) {
                    msg("Режим разработчика недоступен для этого класса ключа.");
                    return true;
                }
                boolean was = AdminConfig.adminMode;
                AdminConfig.setAdminMode(true);
                msg(was
                        ? "Админ-режим уже включён. Вкладка «Разработка» доступна в меню."
                        : "Админ-режим включён. Открыта вкладка «Разработка», мост ботов слушает 127.0.0.1:" + BotBridge.PORT);
                return true;
            }
            case "usermode" -> {
                AdminConfig.setAdminMode(false);
                if (AdminConfig.hackMode) BotBridge.start();
                msg("Пользовательский режим: разработческие вкладки и инструменты скрыты.");
                return true;
            }
            case "hackmode" -> {
                if (!LicenseRole.isCheat()) {
                    msg("Чит-режим недоступен для этого класса ключа.");
                    return true;
                }
                boolean off = !rest.isEmpty() && rest.split("\\s+")[0].toLowerCase(Locale.ROOT).matches("off|выкл|0|false");
                MinecraftClient mc = MinecraftClient.getInstance();
                if (off) {
                    if (AdminConfig.hackMode) {
                        AdminConfig.hackMode = false;
                        for (Module m : ModuleManager.all()) {
                            if (m.category() == Category.HACK && m.isEnabled()) m.loadEnabled(false);
                        }
                        HackFx.setTarget(false);
                        ConfigManager.save();
                    }
                } else {
                    AdminConfig.hackMode = true;
                    HackFx.setTarget(true);
                    BotBridge.start();
                    ConfigManager.save();
                }
                if (mc != null) {
                    mc.execute(() -> mc.setScreen(new ClickGuiScreen()));
                }
                return true;
            }
            case "browser" -> {
                if (!LicenseRole.isDeveloper()) {
                    msg("Браузер доступен только на ключе разработчика или тестера.");
                    return true;
                }
                if (!AdminConfig.adminMode) {
                    msg("Включи режим разработчика: .adminmode");
                    return true;
                }
                DevTools.openBrowser();
                msg("Открываю браузер...");
                return true;
            }
            case "py" -> {
                if (!LicenseRole.isDeveloper()) {
                    msg("Редактор Python доступен только на ключе разработчика или тестера.");
                    return true;
                }
                if (!AdminConfig.adminMode) {
                    msg("Включи режим разработчика: .adminmode");
                    return true;
                }
                DevTools.openPythonEditor();
                msg("Открываю редактор Python-скриптов...");
                return true;
            }
            case "ip" -> {
                if (!LicenseRole.isDeveloper()) {
                    msg("Обход IP доступен только на ключе разработчика или тестера.");
                    return true;
                }
                String a = rest.isEmpty() ? "status" : rest.split("\\s+")[0].toLowerCase(Locale.ROOT);
                switch (a) {
                    case "on" -> ProxyManager.enable(true);
                    case "off" -> ProxyManager.disable();
                    case "next" -> ProxyManager.rotate();
                    case "update", "free" -> ProxyManager.downloadFree();
                    case "status" -> msg(ProxyManager.status());
                    default -> msg("Команды: .ip on | off | next | update | status");
                }
                return true;
            }
            case "menu" -> {
                MinecraftClient mc = MinecraftClient.getInstance();
                mc.execute(() -> mc.setScreen(new ClickGuiScreen()));
                return true;
            }
            case "toggle", "t", "on", "off" -> {
                cmdModule(cmd, rest);
                return true;
            }
            case "set" -> {
                cmdSet(rest);
                return true;
            }
            case "get", "info" -> {
                cmdInfo(rest);
                return true;
            }
            case "modules", "mods", "list" -> {
                cmdModules(rest);
                return true;
            }
            case "theme" -> {
                cmdTheme(rest);
                return true;
            }
            case "scale" -> {
                cmdScale(rest);
                return true;
            }
            case "lang", "language" -> {
                cmdLang(rest);
                return true;
            }
            case "cosmetic", "cosmetics" -> {
                cmdCosmetic(rest);
                return true;
            }
            case "console" -> {
                cmdConsole(rest);
                return true;
            }
            case "anim", "animations" -> {
                cmdAnim(rest);
                return true;
            }
            case "ai" -> {
                cmdAi(rest);
                return true;
            }
            case "config", "cfg" -> {
                cmdConfig(rest);
                return true;
            }

            case "help" -> {
                msg("Управление: .toggle <модуль> [on|off] | .on/.off <модуль> | .modules [кат.] | .set <модуль> <настр.> <знач.> | .get <модуль>");
                msg("Вид: .theme [id|next] | .scale <0.8-1.3> | .lang [ru|en] | .console [on|off] | .anim [on|off] | .cosmetic <wings|hat|mask> [on|off]");
                msg("Конфиги: .config list|save <имя>|load <имя>|del <имя>");
                msg("ИИ: .ai gigachat <ключ> | .ai key <ключ> | .ai provider gigachat|openai | .ai model <м> | .ai ask <запрос> | .ai apply | .ai status");
                msg("Прочее: .menu — меню; .ip on|off|next|update|status — обход; .adminmode/.usermode; .browser; .py");
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    // ---------------- модули ----------------

    private static Module findModule(String q) {
        if (q == null) return null;
        String s = q.trim();
        if (s.isEmpty()) return null;
        Module m = ModuleManager.byId(s);
        if (m != null) return m;
        for (Module x : ModuleManager.all()) {
            if (x.id().equalsIgnoreCase(s) || x.name().equalsIgnoreCase(s)) return x;
        }
        for (Module x : ModuleManager.all()) {
            if (x.id().replace("_", "").equalsIgnoreCase(s.replace("_", ""))) return x;
        }
        return null;
    }

    private static Boolean parseBool(String s) {
        if (s == null) return null;
        String v = s.trim().toLowerCase(Locale.ROOT);
        switch (v) {
            case "on", "true", "1", "yes", "y", "вкл", "включить", "да" -> {
                return Boolean.TRUE;
            }
            case "off", "false", "0", "no", "n", "выкл", "выключить", "нет" -> {
                return Boolean.FALSE;
            }
            default -> {
                return null;
            }
        }
    }

    private static void cmdModule(String cmd, String rest) {
        String[] a = rest.isEmpty() ? new String[0] : rest.split("\\s+", 2);
        if (a.length == 0) {
            msg("Использование: .toggle <модуль> [on|off] | .on <модуль> | .off <модуль>");
            return;
        }
        Module m = findModule(a[0]);
        if (m == null) {
            msg("Модуль не найден: " + a[0] + " (список: .modules)");
            return;
        }
        Boolean state;
        if (cmd.equals("on")) state = Boolean.TRUE;
        else if (cmd.equals("off")) state = Boolean.FALSE;
        else if (a.length > 1) {
            state = parseBool(a[1]);
            if (state == null) {
                msg("Укажи on или off");
                return;
            }
        } else {
            state = !m.isEnabled();
        }
        if (state && m.category() == Category.HACK && !AdminConfig.hackMode) {
            msg("Модуль недоступен в текущем режиме: " + a[0]);
            return;
        }
        if (m.isEnabled() == state) {
            msg(m.name() + " уже " + (state ? "включён" : "выключен"));
            return;
        }
        m.setEnabled(state);
        msg(m.name() + " [" + m.id() + "] -> " + (state ? "ВКЛ" : "ВЫКЛ"));
    }

    private static void cmdSet(String rest) {
        if (rest.isEmpty()) {
            msg("Использование: .set <модуль> <настройка> <значение>");
            return;
        }
        String[] a = rest.split("\\s+", 3);
        if (a.length < 3) {
            msg("Использование: .set <модуль> <настройка> <значение>");
            return;
        }
        Module m = findModule(a[0]);
        if (m == null) {
            msg("Модуль не найден: " + a[0]);
            return;
        }
        String sid = a[1];
        Setting<?> target = null;
        for (Setting<?> s : m.settings()) {
            if (s.id().equalsIgnoreCase(sid) || s.label().equalsIgnoreCase(sid)) {
                target = s;
                break;
            }
        }
        if (target == null) {
            for (Setting<?> s : m.settings()) {
                if (s.id().toLowerCase(Locale.ROOT).startsWith(sid.toLowerCase(Locale.ROOT))) {
                    target = s;
                    break;
                }
            }
        }
        if (target == null) {
            StringBuilder ids = new StringBuilder();
            for (Setting<?> s : m.settings()) ids.append(ids.length() > 0 ? ", " : "").append(s.id());
            msg("Настройка не найдена: " + sid + (ids.length() > 0 ? " · доступны: " + ids : " · у модуля нет настроек"));
            return;
        }
        String value = a[2].trim();
        boolean ok = false;
        if (target instanceof BooleanSetting) {
            Boolean b = parseBool(value);
            if (b != null) {
                target.load(b);
                ok = true;
            } else {
                msg("Значение должно быть on/off (или true/false)");
                return;
            }
        } else if (target instanceof SliderSetting sl) {
            try {
                sl.load(Double.parseDouble(value.replace(',', '.')));
                ok = true;
            } catch (Exception e) {
                msg("Нужно число в диапазоне " + sl.min + ".." + sl.max);
                return;
            }
        } else if (target instanceof DropdownSetting dd) {
            String v = value.toLowerCase(Locale.ROOT);
            if (v.equals("next") || v.equals("след") || v.equals("следующий")) {
                dd.cycle();
                ok = true;
            } else {
                int idx = -1;
                try {
                    idx = Integer.parseInt(v);
                } catch (Exception ignored) {
                }
                if (idx >= 0 && idx < dd.options.size()) {
                    dd.select(idx);
                    ok = true;
                } else {
                    for (String opt : dd.options) {
                        if (opt.equalsIgnoreCase(value)) {
                            dd.load(opt);
                            ok = true;
                            break;
                        }
                    }
                    if (!ok) {
                        for (String opt : dd.options) {
                            if (opt.toLowerCase(Locale.ROOT).startsWith(v)) {
                                dd.load(opt);
                                ok = true;
                                break;
                            }
                        }
                    }
                }
            }
            if (!ok) {
                msg("Варианты: " + String.join(", ", dd.options));
                return;
            }
        } else if (target instanceof ColorSetting) {
            Integer rgb = parseColor(value);
            if (rgb == null) {
                msg("Цвет: #RRGGBB или название (red, green, blue, white, yellow, purple, orange, cyan, pink, gray)");
                return;
            }
            target.load(rgb);
            ok = true;
        } else {
            msg("Этот тип настройки нельзя задать командой");
            return;
        }
        if (ok) {
            ConfigManager.save();
            msg(m.name() + "." + target.id() + " = " + displayValue(target));
        }
    }

    private static Integer parseColor(String value) {
        String v = value.trim().toLowerCase(Locale.ROOT);
        switch (v) {
            case "red", "красный" -> {
                return 0xFF0000;
            }
            case "green", "зелёный", "зеленый" -> {
                return 0x44D17A;
            }
            case "blue", "синий" -> {
                return 0x4DA6FF;
            }
            case "white", "белый" -> {
                return 0xFFFFFF;
            }
            case "black", "чёрный", "черный" -> {
                return 0x000000;
            }
            case "yellow", "жёлтый", "желтый" -> {
                return 0xFFE14D;
            }
            case "purple", "фиолетовый" -> {
                return 0xB06BFF;
            }
            case "orange", "оранжевый" -> {
                return 0xFF8A1F;
            }
            case "cyan", "голубой" -> {
                return 0x35D0E0;
            }
            case "pink", "розовый" -> {
                return 0xFF69B4;
            }
            case "gray", "grey", "серый" -> {
                return 0x8A8A93;
            }
            default -> {
            }
        }
        String h = v;
        if (h.startsWith("#")) h = h.substring(1);
        else if (h.startsWith("0x")) h = h.substring(2);
        try {
            if (h.length() != 6) return null;
            return Integer.parseInt(h, 16) & 0xFFFFFF;
        } catch (Exception e) {
            return null;
        }
    }

    private static String displayValue(Setting<?> s) {
        if (s instanceof SliderSetting sl) return sl.displayValue();
        if (s instanceof ColorSetting c) return c.hex();
        return String.valueOf(s.save());
    }

    private static void cmdInfo(String rest) {
        Module m = findModule(rest);
        if (m == null) {
            msg(rest.isEmpty() ? "Использование: .get <модуль>" : "Модуль не найден: " + rest);
            return;
        }
        msg(m.name() + " (" + m.id() + ") · " + m.category().displayName + " · " + (m.isEnabled() ? "ВКЛ" : "ВЫКЛ"));
        if (!m.description().isEmpty()) msg("  " + m.description());
        if (m.settings().isEmpty()) {
            msg("  настроек нет");
            return;
        }
        StringBuilder sb = new StringBuilder("  настройки:");
        for (Setting<?> s : m.settings()) {
            sb.append(s.id()).append('=').append(displayValue(s)).append("; ");
        }
        msg(sb.toString());
    }

    private static void cmdModules(String rest) {
        String filter = rest.isEmpty() ? "" : rest.split("\\s+")[0].toLowerCase(Locale.ROOT);
        int shown = 0;
        for (Category cat : Category.values()) {
            if (cat == Category.HACK && !AdminConfig.hackMode) continue;
            if (!filter.isEmpty() && !cat.name().toLowerCase(Locale.ROOT).startsWith(filter)
                    && !cat.displayName.toLowerCase(Locale.ROOT).startsWith(filter)) {
                continue;
            }
            List<Module> list = ModuleManager.byCategory(cat);
            if (list.isEmpty()) continue;
            StringBuilder sb = new StringBuilder(cat.displayName).append(" (").append(list.size()).append("): ");
            for (int i = 0; i < list.size(); i++) {
                Module m = list.get(i);
                if (i > 0) sb.append(", ");
                sb.append(m.id()).append(m.isEnabled() ? "[+]" : "[-]");
            }
            msg(sb.toString());
            shown++;
        }
        if (shown == 0) msg("Ничего не найдено. Категории: hud, visuals, marks, utilities" + (AdminConfig.hackMode ? ", hack" : ""));
        else msg("[+] = включён, [-] = выключен · .toggle <id> · .set <id> <настройка> <значение> · .get <id>");
    }

    // ---------------- вид и настройки клиента ----------------

    private static void cmdTheme(String rest) {
        String arg = rest.isEmpty() ? "next" : rest.split("\\s+")[0];
        if (arg.equalsIgnoreCase("next") || arg.equalsIgnoreCase("след") || arg.equalsIgnoreCase("переключить")) {
            ThemeManager.next();
        } else {
            boolean found = false;
            for (ThemeManager.Preset p : ThemeManager.presets()) {
                if (p.id.equalsIgnoreCase(arg) || p.name.equalsIgnoreCase(arg)) {
                    ThemeManager.apply(p.id);
                    found = true;
                    break;
                }
            }
            if (!found) {
                StringBuilder sb = new StringBuilder();
                for (ThemeManager.Preset p : ThemeManager.presets()) sb.append(sb.length() > 0 ? ", " : "").append(p.id);
                msg("Тема не найдена. Доступны: " + sb);
                return;
            }
        }
        ConfigManager.save();
        msg("Тема: " + ThemeManager.current().name + " (" + ThemeManager.currentId() + ")");
    }

    private static void cmdScale(String rest) {
        if (rest.isEmpty()) {
            msg("Масштаб меню: " + String.format("%.2f", AdminConfig.menuScale) + " (0.8..1.3) · .scale <число>");
            return;
        }
        try {
            float v = Float.parseFloat(rest.split("\\s+")[0].replace(',', '.'));
            if (v < 0.8f || v > 1.3f) {
                msg("Допустимо 0.8..1.3");
                return;
            }
            AdminConfig.menuScale = v;
            ConfigManager.save();
            msg("Масштаб меню: " + String.format("%.2f", v));
        } catch (Exception e) {
            msg("Использование: .scale 0.8..1.3");
        }
    }

    private static void cmdLang(String rest) {
        String a = rest.isEmpty() ? "" : rest.split("\\s+")[0].toLowerCase(Locale.ROOT);
        if (a.isEmpty() || a.equals("toggle") || a.equals("next")) {
            Lang.toggle();
        } else if (a.equals("ru") || a.equals("рус") || a.equals("русский")) {
            AdminConfig.language = "ru";
        } else if (a.equals("en") || a.equals("англ") || a.equals("english")) {
            AdminConfig.language = "en";
        } else {
            msg("Использование: .lang ru | en");
            return;
        }
        ConfigManager.save();
        msg("Язык: " + ("en".equalsIgnoreCase(AdminConfig.language) ? "English" : "Русский"));
    }

    private static void cmdCosmetic(String rest) {
        if (!LicenseRole.isDeveloper()) {
            msg("Косметика доступна только на ключе разработчика или тестера.");
            return;
        }
        String[] a = rest.isEmpty() ? new String[0] : rest.split("\\s+", 2);
        if (a.length == 0) {
            msg("Косметика: wings=" + onOff(AdminConfig.wings) + ", hat=" + onOff(AdminConfig.hat) + ", mask=" + onOff(AdminConfig.mask)
                    + " · .cosmetic <wings|hat|mask> [on|off]");
            return;
        }
        String item = a[0].toLowerCase(Locale.ROOT);
        Boolean cur;
        if (item.equals("wings") || item.equals("крылья")) cur = AdminConfig.wings;
        else if (item.equals("hat") || item.equals("шляпа")) cur = AdminConfig.hat;
        else if (item.equals("mask") || item.equals("маска")) cur = AdminConfig.mask;
        else {
            msg("Использование: .cosmetic <wings|hat|mask> [on|off]");
            return;
        }
        Boolean state = a.length > 1 ? parseBool(a[1]) : null;
        boolean val = state == null ? !cur : state;
        if (item.equals("wings") || item.equals("крылья")) AdminConfig.wings = val;
        else if (item.equals("hat") || item.equals("шляпа")) AdminConfig.hat = val;
        else AdminConfig.mask = val;
        ConfigManager.save();
        msg("Косметика " + item + ": " + onOff(val));
    }

    private static void cmdConsole(String rest) {
        if (!LicenseRole.canUseConsole()) {
            msg("Консоль доступна только на ключе разработчика, чит-ключе или тестера.");
            return;
        }
        Boolean b = rest.isEmpty() ? null : parseBool(rest.split("\\s+")[0]);
        AdminConfig.consoleOpen = b == null ? !AdminConfig.consoleOpen : b;
        ConfigManager.save();
        msg("Консоль в меню: " + onOff(AdminConfig.consoleOpen));
    }

    private static void cmdAnim(String rest) {
        Boolean b = rest.isEmpty() ? null : parseBool(rest.split("\\s+")[0]);
        AdminConfig.uiAnimations = b == null ? !AdminConfig.uiAnimations : b;
        ConfigManager.save();
        msg("Анимации интерфейса: " + onOff(AdminConfig.uiAnimations));
    }

    private static String onOff(boolean v) {
        return v ? "ВКЛ" : "ВЫКЛ";
    }

    // ---------------- ИИ ----------------

    private static void cmdAi(String rest) {
        String sub = rest.isEmpty() ? "status" : rest.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        String arg = rest.isEmpty() ? "" : rest.substring(sub.length()).trim();
        switch (sub) {
            case "status", "статус", "info" -> aiStatus();
            case "gigachat", "giga" -> {
                if (arg.isEmpty()) {
                    msg("Использование: .ai gigachat <ключ авторизации GigaChat>");
                    return;
                }
                String key = AiManager.cleanKey(arg);
                if (key.isEmpty()) {
                    msg("Пустой ключ");
                    return;
                }
                AdminConfig.aiProvider = "gigachat";
                AdminConfig.aiGigaKey = key;
                if (AdminConfig.aiGigaScope == null || AdminConfig.aiGigaScope.isEmpty()) {
                    AdminConfig.aiGigaScope = AdminConfig.AI_DEFAULT_SCOPE_GIGA;
                }
                if (AdminConfig.aiModel == null || !AdminConfig.aiModel.toLowerCase(Locale.ROOT).contains("gigachat")) {
                    AdminConfig.aiModel = AdminConfig.AI_DEFAULT_MODEL_GIGA;
                }
                ConfigManager.save();
                msg("ИИ: провайдер GigaChat, ключ сохранён (" + keyTail(key) + "), модель " + AdminConfig.aiModel + ", scope " + AdminConfig.aiGigaScope);
            }
            case "openai", "openrouter" -> {
                if (arg.isEmpty()) {
                    msg("Использование: .ai openai <токен> [модель]");
                    return;
                }
                String[] t = arg.split("\\s+", 2);
                String key = AiManager.cleanKey(t[0]);
                AdminConfig.aiProvider = "openai";
                AdminConfig.aiToken = key;
                if (AdminConfig.aiModel == null || AdminConfig.aiModel.toLowerCase(Locale.ROOT).contains("gigachat")) {
                    AdminConfig.aiModel = AdminConfig.AI_DEFAULT_MODEL_OPENAI;
                }
                if (AdminConfig.aiBaseUrl == null || AdminConfig.aiBaseUrl.isEmpty()) {
                    AdminConfig.aiBaseUrl = AdminConfig.AI_DEFAULT_URL_OPENAI;
                }
                if (t.length > 1 && !t[1].trim().isEmpty()) AdminConfig.aiModel = t[1].trim();
                ConfigManager.save();
                msg("ИИ: провайдер OpenAI-совместимый, токен сохранён (" + keyTail(key) + "), модель " + AdminConfig.aiModel + ", URL " + AdminConfig.aiBaseUrl);
            }
            case "key", "token", "ключ", "токен" -> {
                if (arg.isEmpty()) {
                    msg("Использование: .ai key <ключ для " + AdminConfig.aiProviderName() + "> · .ai gigachat <ключ> — сразу GigaChat");
                    return;
                }
                String key = AiManager.cleanKey(arg);
                AdminConfig.setAiActiveKey(key);
                ConfigManager.save();
                msg("ИИ: ключ (" + AdminConfig.aiProviderName() + ") сохранён (" + keyTail(key) + ")");
            }
            case "provider", "провайдер" -> {
                if (arg.isEmpty()) {
                    msg("Провайдер: " + AdminConfig.aiProviderName() + " · .ai provider gigachat|openai");
                    return;
                }
                String p = arg.split("\\s+")[0].toLowerCase(Locale.ROOT);
                if (p.equals("gigachat") || p.equals("giga")) {
                    AdminConfig.aiProvider = "gigachat";
                    if (AdminConfig.aiModel == null || !AdminConfig.aiModel.toLowerCase(Locale.ROOT).contains("gigachat")) {
                        AdminConfig.aiModel = AdminConfig.AI_DEFAULT_MODEL_GIGA;
                    }
                } else if (p.equals("openai") || p.equals("openrouter") || p.equals("openai-совместимый")) {
                    AdminConfig.aiProvider = "openai";
                    if (AdminConfig.aiModel == null || AdminConfig.aiModel.toLowerCase(Locale.ROOT).contains("gigachat")) {
                        AdminConfig.aiModel = AdminConfig.AI_DEFAULT_MODEL_OPENAI;
                    }
                } else {
                    msg("Использование: .ai provider gigachat | openai");
                    return;
                }
                ConfigManager.save();
                msg("ИИ: провайдер " + AdminConfig.aiProviderName() + ", модель " + AdminConfig.aiModel
                        + ", ключ " + (AdminConfig.aiActiveKey().isEmpty() ? "НЕ ЗАДАН" : "задан"));
            }
            case "model", "модель" -> {
                if (arg.isEmpty()) {
                    msg("Модель: " + AdminConfig.aiModel + " · .ai model <модель>");
                    return;
                }
                AdminConfig.aiModel = arg.split("\\s+")[0];
                ConfigManager.save();
                msg("ИИ: модель " + AdminConfig.aiModel);
            }
            case "url" -> {
                if (arg.isEmpty()) {
                    msg("URL: " + AdminConfig.aiBaseUrl);
                    return;
                }
                if (AdminConfig.isGiga()) {
                    msg("Для GigaChat URL встроен в клиент и не настраивается");
                    return;
                }
                AdminConfig.aiBaseUrl = arg.split("\\s+")[0];
                ConfigManager.save();
                msg("ИИ: URL " + AdminConfig.aiBaseUrl);
            }
            case "scope" -> {
                if (arg.isEmpty()) {
                    msg("Scope GigaChat: " + AdminConfig.aiGigaScope + " · .ai scope GIGACHAT_API_PERS|B2B|CORP");
                    return;
                }
                AdminConfig.aiGigaScope = arg.split("\\s+")[0];
                ConfigManager.save();
                msg("ИИ: scope " + AdminConfig.aiGigaScope);
            }
            case "clear", "сброс" -> {
                AiManager.clearKey();
                ConfigManager.save();
                msg("ИИ: ключ " + AdminConfig.aiProviderName() + " удалён");
            }
            case "ask", "спросить", "запрос" -> {
                if (arg.isEmpty()) {
                    msg("Использование: .ai ask <запрос, например: включи Fullbright и Hitboxes>");
                    return;
                }
                AiManager.ask(arg);
                msg("ИИ (" + AdminConfig.aiProviderName() + " / " + AdminConfig.aiModel + "): " + AiManager.status());
            }
            case "apply", "применить" -> {
                AiManager.applyActions();
                msg("ИИ: " + AiManager.applied());
            }
            case "reply", "ответ" -> {
                msg("ИИ: " + (AiManager.reply().isEmpty() ? "(пусто)" : AiManager.reply()));
            }
            default -> msg("Команды ИИ: .ai status | .ai gigachat <ключ> | .ai key <ключ> | .ai provider gigachat|openai | .ai model <м> | .ai url <u> | .ai scope <s> | .ai clear | .ai ask <запрос> | .ai apply");
        }
    }

    private static String keyTail(String key) {
        if (key == null) return "";
        return "…" + key.substring(Math.max(0, key.length() - 4));
    }

    private static void aiStatus() {
        msg("ИИ · провайдер: " + AdminConfig.aiProviderName() + " · модель: " + AdminConfig.aiModel);
        String key = AdminConfig.aiActiveKey();
        msg("  ключ: " + (key.isEmpty() ? "НЕ ЗАДАН" : "задан (" + keyTail(key) + ")")
                + (AdminConfig.isGiga() ? " · scope: " + AdminConfig.aiGigaScope : " · URL: " + AdminConfig.aiBaseUrl));
        msg("  статус: " + AiManager.status());
        if (!AiManager.reply().isEmpty()) msg("  ответ: " + AiManager.reply());
        if (AiManager.actionCount() > 0) msg("  действий: " + AiManager.actionCount() + " — применить: .ai apply");
    }

    // ---------------- обновления ----------------

    private static void cmdUpdates(String rest) {
        String[] a = rest.isEmpty() ? new String[0] : rest.split("\\s+", 2);
        String sub = a.length == 0 ? "status" : a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "repo", "репо", "repo_" -> {
                if (a.length < 2 || a[1].trim().isEmpty()) {
                    msg("Использование: .updates repo ник/репо");
                    return;
                }
                String r = a[1].trim().replace("https://github.com/", "").replace("http://github.com/", "");
                while (r.endsWith("/")) r = r.substring(0, r.length() - 1);
                while (r.startsWith("/")) r = r.substring(1);
                AdminConfig.updateRepo = r;
                ConfigManager.save();
                msg("Репозиторий обновлений: " + r);
                UpdatesManager.refresh(true);
            }
            case "refresh", "обновить", "check" -> {
                UpdatesManager.refresh(true);
                msg("Обновления: " + UpdatesManager.status());
            }
            default -> msg("Обновления: " + UpdatesManager.status() + " · репо: "
                    + (UpdatesManager.repo().isEmpty() ? "не задан" : UpdatesManager.repo())
                    + " · .updates [status | refresh | repo ник/репо]");
        }
    }

    // ---------------- профили конфигов ----------------

    private static void cmdConfig(String rest) {
        String[] a = rest.isEmpty() ? new String[0] : rest.split("\\s+", 2);
        String sub = a.length == 0 ? "list" : a[0].toLowerCase(Locale.ROOT);
        String name = a.length > 1 ? a[1].trim() : "";
        switch (sub) {
            case "list", "список" -> {
                List<String> list = ConfigProfiles.list();
                msg(list.isEmpty() ? "Профилей нет · .config save <имя>" : "Профили: " + String.join(", ", list));
            }
            case "save", "сохранить" -> {
                if (name.isEmpty()) {
                    msg("Использование: .config save <имя>");
                    return;
                }
                msg(ConfigProfiles.save(name) ? "Профиль сохранён: " + name : "Не удалось сохранить профиль: " + name);
            }
            case "load", "загрузить" -> {
                if (name.isEmpty()) {
                    msg("Использование: .config load <имя>");
                    return;
                }
                if (ConfigProfiles.load(name)) {
                    HackFx.init(AdminConfig.hackMode);
                    msg("Профиль загружен: " + name);
                } else {
                    msg("Профиль не найден: " + name + " (список: .config list)");
                }
            }
            case "del", "delete", "удалить" -> {
                if (name.isEmpty()) {
                    msg("Использование: .config del <имя>");
                    return;
                }
                msg(ConfigProfiles.delete(name) ? "Профиль удалён: " + name : "Профиль не найден: " + name);
            }
            case "reload", "перезагрузить" -> {
                ConfigManager.load();
                HackFx.init(AdminConfig.hackMode);
                msg("Конфиг перечитан с диска");
            }
            default -> msg("Использование: .config list | save <имя> | load <имя> | del <имя> | reload");
        }
    }

    public static void msg(String s) {
        ConsoleLog.add("[Мухосранск] " + s);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;
        Text t = Text.literal("§b[Мухосранск] §f" + s);
        if (mc.player != null) {
            mc.player.sendMessage(t, false);
        } else if (mc.inGameHud != null) {
            mc.inGameHud.getChatHud().addMessage(t);
        }
    }
}
