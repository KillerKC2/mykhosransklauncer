package com.realvisuals.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.realvisuals.core.Lang;
import com.realvisuals.core.ResourcePackMaker;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Util;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Вкладка «Ресурсы»: скачивание ресурспаков/шейдеров с Modrinth (api.modrinth.com) и создание своего пака. */
public final class ResourceTab {
    private static final class Entry {
        String id, title, desc;
        long downloads;
    }

    private static final List<Entry> RESULTS = new ArrayList<>();
    private static volatile String status = "Поиск ещё не выполнялся";
    private static volatile boolean busy = false;
    private static volatile int mode = 0;
    private static volatile String lastPack = "";

    private ResourceTab() {
    }

    public static void render(ClickGuiScreen host, DrawContext ctx, TextRenderer tr, int x, int y0, int w, int h, int mouseX, int mouseY, int scroll) {
        UiInputs.onSubmit("resSearch", ResourceTab::doSearch);
        ctx.enableScissor(x, y0, x + w, y0 + h);
        int vt = y0, vb = y0 + h;
        int y = y0 - scroll;
        int startY = y;
        int left = x + 2, rw = w - 6;

        y = DeveloperTab.header(ctx, tr, left, y, Lang.t("Ресурспаки и шейдеры (Modrinth)"));
        y = DeveloperTab.hint(ctx, tr, left, y, "Каталог Modrinth. Скачанное кладётся в resourcepacks / shaderpacks игры.", rw, vt, vb);
        y = DeveloperTab.buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{"Режим: " + (mode == 0 ? Lang.t("Ресурспаки") : Lang.t("Шейдеры")), "Открыть resourcepacks", "Открыть shaderpacks"},
                new Runnable[]{() -> mode = 1 - mode, ResourceTab::openResourcepacks, ResourceTab::openShaderpacks});
        y = Widgets.input(host, ctx, tr, "resSearch", "Поиск по Modrinth (pvp, faithful, shaders…)", left, y, rw, 22, mouseX, mouseY, vt, vb);
        y = DeveloperTab.btn(host, ctx, tr, busy ? "Поиск..." : Lang.t("Найти"), left, y, 90, 22, mouseX, mouseY, vt, vb, ResourceTab::doSearch);
        y = DeveloperTab.hint(ctx, tr, left, y, "Статус: " + status, rw, vt, vb);
        List<Entry> copy;
        synchronized (RESULTS) {
            copy = new ArrayList<>(RESULTS);
        }
        for (Entry e : copy) {
            if (y + 34 > vt && y < vb) {
                RenderUtil.roundedRect(ctx, left, y, rw, 32, 6, Theme.BG_CARD);
                ctx.drawText(tr, RenderUtil.trim(tr, e.title + "  ·  " + e.downloads + " загрузок", rw - 96), left + 8, y + 5, Theme.TEXT, false);
                ctx.drawText(tr, RenderUtil.trim(tr, e.desc, rw - 96), left + 8, y + 17, Theme.TEXT_MUTED, false);
                final Entry fe = e;
                DeveloperTab.btn(host, ctx, tr, Lang.t("Скачать"), left + rw - 82, y + 5, 76, 22, mouseX, mouseY, vt, vb, () -> download(fe));
            }
            y += 35;
        }
        y += 10;

        y = DeveloperTab.header(ctx, tr, left, y, Lang.t("Свой ресурспак"));
        y = DeveloperTab.hint(ctx, tr, left, y, "Создаёт .zip в resourcepacks с твоими надписями главного меню (включи в Настройках → Наборы ресурсов).", rw, vt, vb);
        y = Widgets.input(host, ctx, tr, "packName", "Название пака", left, y, rw, 20, mouseX, mouseY, vt, vb);
        y = Widgets.input(host, ctx, tr, "packSingle", "Кнопка «Одиночная игра» (пусто — не менять)", left, y, rw, 20, mouseX, mouseY, vt, vb);
        y = Widgets.input(host, ctx, tr, "packMulti", "Кнопка «Сетевая игра»", left, y, rw, 20, mouseX, mouseY, vt, vb);
        y = Widgets.input(host, ctx, tr, "packOptions", "Кнопка «Настройки...»", left, y, rw, 20, mouseX, mouseY, vt, vb);
        y = Widgets.input(host, ctx, tr, "packQuit", "Кнопка «Выйти из игры»", left, y, rw, 20, mouseX, mouseY, vt, vb);
        y = DeveloperTab.buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{Lang.t("Создать ресурспак"), "Открыть последний"},
                new Runnable[]{ResourceTab::createPack, ResourceTab::openLastPack});
        if (!lastPack.isEmpty()) y = DeveloperTab.hint(ctx, tr, left, y, "Последний: " + lastPack, rw, vt, vb);
        int total = (y - startY) + 12;
        host.setMaxScroll(total - h + 8);
        ctx.disableScissor();
    }

    private static String httpGet(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "MukhosranskClient/2.2.2 (https://modrinth.com)");
        try (InputStream in = c.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } finally {
            c.disconnect();
        }
    }

    private static void doSearch() {
        if (busy) return;
        String q = UiInputs.get("resSearch").trim();
        final int m = mode;
        busy = true;
        status = "Запрос к Modrinth...";
        Thread t = new Thread(() -> {
            try {
                String type = m == 1 ? "shader" : "resourcepack";
                String facets = URLEncoder.encode("[[\"project_type:" + type + "\"]]", StandardCharsets.UTF_8);
                String url = "https://api.modrinth.com/v2/search?limit=10&index=relevance&query=" + URLEncoder.encode(q, StandardCharsets.UTF_8) + "&facets=" + facets;
                String body = httpGet(url);
                JsonArray hits = JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("hits");
                List<Entry> list = new ArrayList<>();
                for (JsonElement he : hits) {
                    JsonObject o = he.getAsJsonObject();
                    Entry e = new Entry();
                    e.id = o.get("project_id").getAsString();
                    e.title = o.get("title").getAsString();
                    e.desc = o.has("description") ? o.get("description").getAsString() : "";
                    e.downloads = o.has("downloads") ? o.get("downloads").getAsLong() : 0;
                    list.add(e);
                }
                synchronized (RESULTS) {
                    RESULTS.clear();
                    RESULTS.addAll(list);
                }
                status = "Найдено: " + list.size() + " (" + type + ")";
            } catch (Throwable ex) {
                status = "Ошибка поиска: " + ex;
            } finally {
                busy = false;
            }
        }, "MukhosranskModrinth");
        t.setDaemon(true);
        t.start();
    }

    private static void download(Entry e) {
        if (busy) return;
        final int m = mode;
        busy = true;
        status = "Скачиваю " + e.title + "...";
        Thread t = new Thread(() -> {
            Path tmp = null;
            try {
                String body = httpGet("https://api.modrinth.com/v2/project/" + e.id + "/version");
                JsonArray versions = JsonParser.parseString(body).getAsJsonArray();
                if (versions.size() == 0) {
                    status = "Нет версий для " + e.title;
                    return;
                }
                JsonObject chosen = null;
                JsonObject fallback = null;
                String gameVer = "1.21.11";
                try {
                    gameVer = MinecraftClient.getInstance().getGameVersion();
                } catch (Throwable ignored) {
                }
                for (JsonElement ve : versions) {
                    if (!ve.isJsonObject()) continue;
                    JsonObject v = ve.getAsJsonObject();
                    if (!v.has("files") || v.getAsJsonArray("files").size() == 0) continue;
                    if (fallback == null) fallback = v;
                    boolean gameOk = false;
                    if (v.has("game_versions")) {
                        for (JsonElement gv : v.getAsJsonArray("game_versions")) {
                            if (gv.getAsString().equals(gameVer)) { gameOk = true; break; }
                        }
                    }
                    if (!gameOk) continue;
                    if (m == 1) {
                        // шейдеры: предпочитаем версии под Iris/Fabric
                        boolean loaderOk = false;
                        if (v.has("loaders")) {
                            for (JsonElement ld : v.getAsJsonArray("loaders")) {
                                String l = ld.getAsString().toLowerCase();
                                if (l.contains("iris") || l.contains("fabric") || l.contains("canvas")) { loaderOk = true; break; }
                            }
                        }
                        if (!loaderOk) continue;
                    }
                    chosen = v;
                    break;
                }
                if (chosen == null) chosen = fallback;
                if (chosen == null) {
                    status = "Нет подходящих файлов для " + e.title;
                    return;
                }
                JsonArray files = chosen.getAsJsonArray("files");
                JsonObject file = null;
                for (JsonElement fe : files) {
                    JsonObject fo = fe.getAsJsonObject();
                    if (fo.has("primary") && fo.get("primary").getAsBoolean()) { file = fo; break; }
                }
                if (file == null) file = files.get(0).getAsJsonObject();
                String url = file.get("url").getAsString();
                String filename = file.get("filename").getAsString().replaceAll("[\\\\/:*?\"<>|]", "_");
                Path dir = MinecraftClient.getInstance().runDirectory.toPath().resolve(m == 1 ? "shaderpacks" : "resourcepacks");
                Files.createDirectories(dir);
                Path dest = dir.resolve(filename);
                tmp = dir.resolve(filename + ".part");
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(120000);
                c.setInstanceFollowRedirects(true);
                c.setRequestProperty("User-Agent", "MukhosranskClient/2.2.2 (https://modrinth.com)");
                int code = c.getResponseCode();
                if (code < 200 || code >= 300) {
                    String err = "";
                    try (InputStream es = c.getErrorStream()) {
                        if (es != null) err = new String(es.readAllBytes(), StandardCharsets.UTF_8);
                    } catch (Throwable ignored) {
                    }
                    c.disconnect();
                    status = "Ошибка скачивания HTTP " + code + (err.isEmpty() ? "" : ": " + err.substring(0, Math.min(120, err.length())));
                    return;
                }
                long total = 0;
                try (InputStream in = c.getInputStream(); OutputStream out = Files.newOutputStream(tmp)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        total += n;
                    }
                }
                c.disconnect();
                if (total < 64) {
                    Files.deleteIfExists(tmp);
                    status = "Файл пустой или повреждён: " + filename;
                    return;
                }
                try {
                    Files.move(tmp, dest, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                } catch (Exception moveErr) {
                    Files.copy(tmp, dest, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    Files.deleteIfExists(tmp);
                }
                tmp = null;
                String verName = chosen.has("version_number") ? chosen.get("version_number").getAsString() : "";
                status = "Скачано: " + filename + (verName.isEmpty() ? "" : " (" + verName + ")") + " → " + dir.getFileName();
            } catch (Throwable ex) {
                String msg = ex.getMessage();
                status = "Ошибка скачивания: " + (msg == null || msg.isEmpty() ? ex.toString() : msg);
                if (tmp != null) {
                    try { Files.deleteIfExists(tmp); } catch (Throwable ignored) {
                    }
                }
            } finally {
                busy = false;
            }
        }, "MukhosranskModrinthDl");
        t.setDaemon(true);
        t.start();
    }
    private static void createPack() {
        try {
            lastPack = ResourcePackMaker.create(UiInputs.get("packName"), UiInputs.get("packSingle"),
                    UiInputs.get("packMulti"), UiInputs.get("packOptions"), UiInputs.get("packQuit"));
            status = "Ресурспак создан: " + lastPack;
        } catch (Throwable ex) {
            status = "Ошибка создания пака: " + ex;
        }
    }

    private static void openLastPack() {
        try {
            if (!lastPack.isEmpty()) {
                Path p = Path.of(lastPack);
                if (p.getParent() != null) Util.getOperatingSystem().open(p.getParent().toFile());
            }
        } catch (Throwable ignored) {
        }
    }

    private static void openResourcepacks() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;
        Path d = mc.runDirectory.toPath().resolve("resourcepacks");
        try {
            Files.createDirectories(d);
        } catch (Exception ignored) {
        }
        Util.getOperatingSystem().open(d.toFile());
    }

    private static void openShaderpacks() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;
        Path d = mc.runDirectory.toPath().resolve("shaderpacks");
        try {
            Files.createDirectories(d);
        } catch (Exception ignored) {
        }
        Util.getOperatingSystem().open(d.toFile());
    }
}
