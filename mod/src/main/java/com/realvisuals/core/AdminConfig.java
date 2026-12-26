package com.realvisuals.core;

import com.google.gson.JsonObject;

/**
 * Настройки админ-режима (.adminmode / .usermode) и разработческих функций.
 * Хранятся в config/mukhosransk/config.json в секции "admin".
 */
public final class AdminConfig {
    private AdminConfig() {
    }

    /** Включён ли режим разработчика: открывает вкладку «Разработка» и инструменты. */
    public static boolean adminMode = false;
    /** Не применять обязательные ресурспаки сервера (кнопка «Не применять»). */
    public static boolean blockRequiredPacks = false;
    /** Своё локальное время суток (визуально, для клиента). */
    public static boolean localTimeEnabled = false;
    /** Время суток в тиках 0..24000 (0 — рассвет, 6000 — полдень, 18000 — ночь). */
    public static int localTime = 6000;
    /** Косметика: крылья, шляпа, маска. */
    public static boolean wings = false;
    public static boolean hat = false;
    public static boolean mask = false;
    /** Анимации интерфейса (плавные переходы меню). */
    public static boolean uiAnimations = true;
    /** Анимация рук: 0 — обычная, 1 — вращение, 2 — без наклона, 3 — спин-сбой. */
    public static int handAnim = 0;
    /** Скорость анимации рук (0.25..4). */
    public static float handAnimSpeed = 1.0f;
    /** Описание клиента (показывается в главном меню). */
    public static String description = "визуальный клиент нового поколения";
    /** Режим стримера: в меню появляется вкладка «Стример» (паника-режим, стрим/запись). */
    public static boolean streamerMode = false;
    /** Скрывать ник в профиле меню клиента (для стрима). */
    public static boolean hideNickname = false;
    /** Обход IP (в игре): трафик сервера через SOCKS5-прокси. */
    public static boolean ipBypass = false;
    /** Индекс последнего использованного прокси (ротация при каждом включении). */
    public static int proxyIndex = -1;
    /** Чит-режим (активируется скрытой командой; в UI не упоминается). */
    public static boolean hackMode = false;
    /** Кастомное главное меню (как на макете). false — обычное ванильное меню Minecraft. */
    public static boolean customMainMenu = true;
    /** Кастомное небо из ресурспака (assets/realvisuals/sky/sky.json). */
    public static boolean customSky = true;
    /** Консоль в меню (панель справа). */
    public static boolean consoleOpen = true;
    /** Масштаб меню (0.8..1.3). */
    public static float menuScale = 1.0f;
    /** Язык интерфейса: ru / en. */
    public static String language = "ru";
    /** Блюр чата (стрим-режим). */
    public static boolean chatBlur = false;
    /** Кот-стример поверх игры. */
    public static boolean catOverlay = false;
    /** GitHub-репозиторий для вкладки «Обновления» (ник/репо); пусто — берётся из -Dmukhosransk.repo от лаунчера. */
    public static String updateRepo = "";
    /** Настройки ИИ-помощника: провайдер "openai" (OpenAI-совместимый API) или "gigachat". */
    public static String aiProvider = "openai";
    public static String aiToken = "";
    public static String aiBaseUrl = "https://openrouter.ai/api/v1/chat/completions";
    public static String aiModel = "openai/gpt-4o-mini";
    /** GigaChat: ключ авторизации (Base64 client_id:client_secret) и scope. */
    public static String aiGigaKey = "";
    public static String aiGigaScope = "GIGACHAT_API_PERS";
    public static final String AI_DEFAULT_URL_OPENAI = "https://openrouter.ai/api/v1/chat/completions";
    public static final String AI_DEFAULT_MODEL_OPENAI = "openai/gpt-4o-mini";
    public static final String AI_DEFAULT_MODEL_GIGA = "GigaChat";
    public static final String AI_DEFAULT_SCOPE_GIGA = "GIGACHAT_API_PERS";
    /** Мини-игры. */
    public static int clickerScore = 0;
    public static int clickerBest = 0;
    public static int casinoCoins = 1000;

    public static void load(JsonObject root) {
        JsonObject a = root.getAsJsonObject("admin");
        if (a == null) return;
        try {
            if (a.has("adminMode")) adminMode = a.get("adminMode").getAsBoolean();
            if (a.has("blockRequiredPacks")) blockRequiredPacks = a.get("blockRequiredPacks").getAsBoolean();
            if (a.has("localTimeEnabled")) localTimeEnabled = a.get("localTimeEnabled").getAsBoolean();
            if (a.has("localTime")) localTime = a.get("localTime").getAsInt();
            if (a.has("wings")) wings = a.get("wings").getAsBoolean();
            if (a.has("hat")) hat = a.get("hat").getAsBoolean();
            if (a.has("mask")) mask = a.get("mask").getAsBoolean();
            if (a.has("uiAnimations")) uiAnimations = a.get("uiAnimations").getAsBoolean();
            if (a.has("handAnim")) handAnim = a.get("handAnim").getAsInt();
            if (a.has("handAnimSpeed")) handAnimSpeed = a.get("handAnimSpeed").getAsFloat();
            if (a.has("description")) description = a.get("description").getAsString();
            if (a.has("streamerMode")) streamerMode = a.get("streamerMode").getAsBoolean();
            if (a.has("hideNickname")) hideNickname = a.get("hideNickname").getAsBoolean();
            if (a.has("ipBypass")) ipBypass = a.get("ipBypass").getAsBoolean();
            if (a.has("proxyIndex")) proxyIndex = a.get("proxyIndex").getAsInt();
            if (a.has("hackMode")) hackMode = a.get("hackMode").getAsBoolean();
            if (a.has("customMainMenu")) customMainMenu = a.get("customMainMenu").getAsBoolean();
            if (a.has("customSky")) customSky = a.get("customSky").getAsBoolean();
            if (a.has("consoleOpen")) consoleOpen = a.get("consoleOpen").getAsBoolean();
            if (a.has("menuScale")) menuScale = a.get("menuScale").getAsFloat();
            if (a.has("language")) language = a.get("language").getAsString();
            if (a.has("chatBlur")) chatBlur = a.get("chatBlur").getAsBoolean();
            if (a.has("catOverlay")) catOverlay = a.get("catOverlay").getAsBoolean();
            if (a.has("updateRepo")) updateRepo = a.get("updateRepo").getAsString();
            if (a.has("aiProvider")) aiProvider = a.get("aiProvider").getAsString();
            if (a.has("aiToken")) aiToken = a.get("aiToken").getAsString();
            if (a.has("aiBaseUrl")) aiBaseUrl = a.get("aiBaseUrl").getAsString();
            if (a.has("aiModel")) aiModel = a.get("aiModel").getAsString();
            if (a.has("aiGigaKey")) aiGigaKey = a.get("aiGigaKey").getAsString();
            if (a.has("aiGigaScope")) aiGigaScope = a.get("aiGigaScope").getAsString();
            if (a.has("clickerScore")) clickerScore = a.get("clickerScore").getAsInt();
            if (a.has("clickerBest")) clickerBest = a.get("clickerBest").getAsInt();
            if (a.has("casinoCoins")) casinoCoins = a.get("casinoCoins").getAsInt();
        } catch (Exception ignored) {
        }
        localTime = ((localTime % 24000) + 24000) % 24000;
        handAnim = ((handAnim % 4) + 4) % 4;
        if (handAnimSpeed < 0.25f || handAnimSpeed > 4f) handAnimSpeed = 1f;
        if (description == null) description = "";
        if (menuScale < 0.75f || menuScale > 1.3f) menuScale = 1f;
        if (language == null || language.isEmpty()) language = "ru";
        if (updateRepo == null) updateRepo = "";
        if (aiProvider == null || aiProvider.isEmpty()) aiProvider = "openai";
        if (!aiProvider.equalsIgnoreCase("gigachat")) aiProvider = "openai";
        if (aiToken == null) aiToken = "";
        if (aiBaseUrl == null || aiBaseUrl.isEmpty()) aiBaseUrl = AI_DEFAULT_URL_OPENAI;
        if (aiModel == null || aiModel.isEmpty()) aiModel = isGiga() ? AI_DEFAULT_MODEL_GIGA : AI_DEFAULT_MODEL_OPENAI;
        if (aiGigaKey == null) aiGigaKey = "";
        if (aiGigaScope == null || aiGigaScope.isEmpty()) aiGigaScope = AI_DEFAULT_SCOPE_GIGA;
        if (casinoCoins < 0) casinoCoins = 1000;
    }

    public static void save(JsonObject root) {
        JsonObject a = new JsonObject();
        a.addProperty("adminMode", adminMode);
        a.addProperty("blockRequiredPacks", blockRequiredPacks);
        a.addProperty("localTimeEnabled", localTimeEnabled);
        a.addProperty("localTime", localTime);
        a.addProperty("wings", wings);
        a.addProperty("hat", hat);
        a.addProperty("mask", mask);
        a.addProperty("uiAnimations", uiAnimations);
        a.addProperty("handAnim", handAnim);
        a.addProperty("handAnimSpeed", handAnimSpeed);
        a.addProperty("description", description == null ? "" : description);
        a.addProperty("streamerMode", streamerMode);
        a.addProperty("hideNickname", hideNickname);
        a.addProperty("ipBypass", ipBypass);
        a.addProperty("proxyIndex", proxyIndex);
        a.addProperty("hackMode", hackMode);
        a.addProperty("customMainMenu", customMainMenu);
        a.addProperty("customSky", customSky);
        a.addProperty("consoleOpen", consoleOpen);
        a.addProperty("menuScale", menuScale);
        a.addProperty("language", language == null ? "ru" : language);
        a.addProperty("chatBlur", chatBlur);
        a.addProperty("catOverlay", catOverlay);
        a.addProperty("updateRepo", updateRepo == null ? "" : updateRepo);
        a.addProperty("aiProvider", aiProvider == null ? "openai" : aiProvider);
        a.addProperty("aiToken", aiToken == null ? "" : aiToken);
        a.addProperty("aiBaseUrl", aiBaseUrl == null ? "" : aiBaseUrl);
        a.addProperty("aiModel", aiModel == null ? "" : aiModel);
        a.addProperty("aiGigaKey", aiGigaKey == null ? "" : aiGigaKey);
        a.addProperty("aiGigaScope", aiGigaScope == null ? AI_DEFAULT_SCOPE_GIGA : aiGigaScope);
        a.addProperty("clickerScore", clickerScore);
        a.addProperty("clickerBest", clickerBest);
        a.addProperty("casinoCoins", casinoCoins);
        root.add("admin", a);
    }

    public static void setAdminMode(boolean on) {
        if (on && !LicenseRole.isDeveloper()) {
            adminMode = false;
            return;
        }
        adminMode = on;
        if (on) {
            BotBridge.start();
        } else {
            BotBridge.stop();
        }
        ConfigManager.save();
    }

    public static boolean isGiga() {
        return "gigachat".equalsIgnoreCase(aiProvider);
    }

    public static String aiProviderName() {
        return isGiga() ? "GigaChat" : "OpenAI-совместимый";
    }

    public static String aiActiveKey() {
        return isGiga() ? (aiGigaKey == null ? "" : aiGigaKey) : (aiToken == null ? "" : aiToken);
    }

    public static void setAiActiveKey(String key) {
        if (isGiga()) aiGigaKey = key == null ? "" : key;
        else aiToken = key == null ? "" : key;
    }

    public static String handAnimName(int mode) {
        return switch (((mode % 4) + 4) % 4) {
            case 1 -> "Вращение";
            case 2 -> "Без наклона";
            case 3 -> "Спин-сбой";
            default -> "Обычная";
        };
    }

    public static String timeLabel(int ticks) {
        int t = ((ticks % 24000) + 24000) % 24000;
        int totalMin = (int) Math.round((t / 24000.0) * 24 * 60);
        int hh = (totalMin / 60) % 24;
        int mm = totalMin % 60;
        return String.format("%02d:%02d", hh, mm);
    }
}
