package com.realvisuals.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Список обновлений клиента: текст берётся из файла UPDATES.md в корне GitHub-репозитория
 * (raw.githubusercontent.com/<repo>/main/UPDATES.md, затем master), запасной вариант — тело
 * последнего GitHub-релиза. Репозиторий задаётся командой .updates repo ник/репо, свойством
 * -Dmukhosransk.repo=... (передаёт лаунчер) или полем config.json.
 */
public final class UpdatesManager {
    private static final String FALLBACK = "# Обновления Мухосранск клиента\n\n"
            + "## 2.2.2 — 23.12.2026\n"
            + "- Исправлен XRay: теперь работает и с Sodium, и в ванильном рендере (скрытие блоков через getRenderType + полная перестройка чанков).\n"
            + "- Исправлен краш при включении косметики (крылья, шляпа, маска): текстуры загружаются корректно.\n"
            + "- Подсветка выбранной вкладки в меню плавно перетекает к новой вкладке.\n"
            + "- Добавлена вкладка «Обновления» в клиент и лаунчер.\n"
            + "- Убраны тряска и глитч из анимации смены режима.\n\n"
            + "## 2.1.0 — 22.12.2026\n"
            + "- Скрытый чит-режим, консоль в меню, чит-модули (KillAura, TriggerBot, AutoSprint, Nuker, AntiAFK, Hitbox Expand, XRay).\n"
            + "- Вкладки: Настройки (масштаб, тема, язык, профили), Игры (кликер, рулетка), ИИ (GigaChat/OpenAI), Ресурсы, Python.\n"
            + "- Косметика, кот-стример, запись экрана, блюр чата, привязка клавиш (СКМ), настройки по ПКМ.\n";

    private static volatile String text = FALLBACK;
    private static volatile String status = "Встроенный список изменений";
    private static volatile boolean busy = false;
    private static volatile long lastFetch = 0L;

    private UpdatesManager() {
    }

    public static void init() {
        loadCache();
        refresh(false);
    }

    public static String text() {
        return text;
    }

    public static String status() {
        return busy ? "Загрузка..." : status;
    }

    public static boolean busy() {
        return busy;
    }

    public static String repo() {
        String r = AdminConfig.updateRepo == null ? "" : AdminConfig.updateRepo.trim();
        if (r.isEmpty()) {
            try {
                r = System.getProperty("mukhosransk.repo", "").trim();
            } catch (Throwable ignored) {
            }
        }
        r = r.replace("https://github.com/", "").replace("http://github.com/", "");
        while (r.startsWith("/")) r = r.substring(1);
        while (r.endsWith("/")) r = r.substring(0, r.length() - 1);
        return r;
    }

    private static Path cacheFile() {
        return ConfigManager.configDir().resolve("updates.txt");
    }

    private static void loadCache() {
        try {
            Path p = cacheFile();
            if (Files.isRegularFile(p)) {
                String s = Files.readString(p, StandardCharsets.UTF_8);
                if (!s.trim().isEmpty()) {
                    text = s;
                    status = "Сохранённый список (обновляется с GitHub)";
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static void refresh(boolean force) {
        if (busy) return;
        String r = repo();
        if (r.isEmpty()) {
            status = "Репозиторий не задан · .updates repo ник/репо";
            return;
        }
        busy = true;
        status = "Загрузка обновлений с GitHub...";
        Thread t = new Thread(() -> {
            try {
                String got = fetch(r);
                if (got != null && !got.trim().isEmpty()) {
                    text = got;
                    status = "Загружено с GitHub (" + r + ")";
                    lastFetch = System.currentTimeMillis();
                    try {
                        Files.createDirectories(ConfigManager.configDir());
                        Files.writeString(cacheFile(), got, StandardCharsets.UTF_8);
                    } catch (Exception ignored) {
                    }
                } else {
                    status = "Не удалось загрузить с GitHub — показан сохранённый список";
                }
            } catch (Throwable ex) {
                status = "Ошибка: " + ex;
            } finally {
                busy = false;
            }
        }, "MukhosranskUpdates");
        t.setDaemon(true);
        t.start();
    }

    private static String fetch(String repo) {
        for (String br : new String[]{"main", "master"}) {
            String s = httpText("https://raw.githubusercontent.com/" + repo + "/" + br + "/UPDATES.md");
            if (s != null && !s.trim().isEmpty()) return s;
        }
        String body = httpText("https://api.github.com/repos/" + repo + "/releases/latest");
        if (body != null) {
            try {
                JsonObject o = JsonParser.parseString(body).getAsJsonObject();
                if (o.has("body") && !o.get("body").isJsonNull()) {
                    String b = o.get("body").getAsString();
                    if (!b.trim().isEmpty()) return b;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static String httpText(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            c.setRequestProperty("User-Agent", "MukhosranskClient/2.2.2");
            c.setRequestProperty("Accept", "application/json, text/plain, */*");
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) return null;
            try (InputStream in = c.getInputStream()) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
