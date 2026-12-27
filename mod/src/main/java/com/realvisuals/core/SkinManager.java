package com.realvisuals.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Система скинов клиента: свои PNG из config/mukhosransk/skins, загрузка по нику
 * (MC-Heads / Minotar) или по прямой ссылке. Выбранный скин применяется к локальному игроку.
 */
public final class SkinManager {
    public record CatalogEntry(String name, String source, Path file, String nick) {
    }

    private static final Identifier SKIN_TEX = Identifier.of("realvisuals", "skin/custom");
    public static final String API_URL = "https://script.google.com/macros/s/AKfycbwhV0PFBHbbhBKjYuGkAF9MrmA62pmlSlZlyQG6E42QAFtRZXybuV_4MTysQmbbayMH/exec";
    private static volatile Path selectedFile = null;
    private static volatile SkinTextures textures = null;
    private static volatile boolean loading = false;
    private static long lastCheck = 0L;
    private static final Map<String, SkinTextures> REMOTE = new ConcurrentHashMap<>();
    private static final Map<String, Long> REMOTE_REQ = new ConcurrentHashMap<>();
    private static final Map<String, byte[]> REMOTE_PENDING = new ConcurrentHashMap<>();

    private SkinManager() {
    }

    public static Path baseDir() {
        MinecraftClient mc = MinecraftClient.getInstance();
        Path root = mc != null ? mc.runDirectory.toPath() : Path.of(".");
        return root.resolve("config").resolve("mukhosransk");
    }

    public static Path skinsDir() {
        return baseDir().resolve("skins");
    }

    private static Path selectedFileTxt() {
        return baseDir().resolve("skin.txt");
    }

    public static void init() {
        try {
            Files.createDirectories(skinsDir());
            Path txt = selectedFileTxt();
            if (Files.isRegularFile(txt)) {
                String name = Files.readString(txt, StandardCharsets.UTF_8).trim();
                if (!name.isEmpty()) {
                    Path p = skinsDir().resolve(name);
                    if (Files.isRegularFile(p)) { selectedFile = p; loading = true; }
                }
            }
        } catch (Throwable t) {
            com.realvisuals.MukhosranskClient.LOGGER.warn("[Мухосранск клиент] Skins init: {}", t.toString());
        }
    }

    public static String selectedName() {
        return selectedFile == null ? "" : selectedFile.getFileName().toString();
    }

    public static SkinTextures current() {
        return textures;
    }

    private static String normName(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
    }

    private static Identifier remoteTexId(String key) {
        String safe = key.replaceAll("[^a-z0-9_]", "_");
        if (safe.length() > 20) safe = safe.substring(0, 20);
        return Identifier.of("realvisuals", "skin/remote_" + safe + "_" + Integer.toHexString(key.hashCode()));
    }

    /** Скин игрока: сначала локальный (для себя), затем скин, загруженный с сервера по нику. */
    public static SkinTextures skinFor(AbstractClientPlayerEntity player) {
        if (player == null) return null;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && (Object) player == mc.player) {
            SkinTextures local = current();
            if (local != null) return local;
        }
        String name = "";
        try {
            name = player.getName().getString();
        } catch (Throwable ignored) {
        }
        String key = normName(name);
        if (key.isEmpty()) return null;
        SkinTextures st = REMOTE.get(key);
        if (st == null) requestRemote(name, key);
        return st;
    }

    private static void requestRemote(String name, String key) {
        long now = System.currentTimeMillis();
        Long last = REMOTE_REQ.get(key);
        if (last != null && now - last < 30000L) return;
        REMOTE_REQ.put(key, now);
        Thread t = new Thread(() -> {
            try {
                String u = API_URL + "?action=skin_get&nick=" + URLEncoder.encode(name, StandardCharsets.UTF_8);
                HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
                c.setConnectTimeout(5000);
                c.setReadTimeout(8000);
                c.setRequestProperty("User-Agent", "MukhosranskClient/2.3.5");
                if (c.getResponseCode() == 200) {
                    String body = new String(c.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                    JsonObject o = JsonParser.parseString(body).getAsJsonObject();
                    if (o.has("ok") && o.get("ok").getAsBoolean() && o.has("png")) {
                        byte[] png = Base64.getDecoder().decode(o.get("png").getAsString());
                        if (png.length > 64 && (png[0] & 0xFF) == 0x89) REMOTE_PENDING.put(key, png);
                    }
                }
                c.disconnect();
            } catch (Throwable ignored) {
            }
        }, "MukhosranskSkinRemote");
        t.setDaemon(true);
        t.start();
    }

    private static void processRemote(MinecraftClient mc) {
        if (REMOTE_PENDING.isEmpty() || mc.getTextureManager() == null) return;
        for (var it = REMOTE_PENDING.entrySet().iterator(); it.hasNext();) {
            var e = it.next();
            it.remove();
            try {
                String key = e.getKey();
                byte[] png = e.getValue();
                if (png == null || png.length < 64) continue;
                NativeImage img;
                try (InputStream in = new ByteArrayInputStream(png)) {
                    img = NativeImage.read(in);
                }
                Identifier tid = remoteTexId(key);
                NativeImageBackedTexture tex = new NativeImageBackedTexture(() -> "mukhosransk-skin-remote", img);
                mc.getTextureManager().registerTexture(tid, tex);
                SkinTextures st = new SkinTextures(new AssetInfo.TextureAssetInfo(tid, tid), null, null, PlayerSkinType.WIDE, false);
                REMOTE.put(key, st);
            } catch (Throwable t) {
                com.realvisuals.MukhosranskClient.LOGGER.warn("[Мухосранск клиент] Не удалось применить чужой скин: {}", t.toString());
            }
        }
    }

    public static List<CatalogEntry> localSkins() {
        List<CatalogEntry> out = new ArrayList<>();
        try {
            Files.createDirectories(skinsDir());
            try (var stream = Files.list(skinsDir())) {
                stream.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".png"))
                        .sorted()
                        .forEach(p -> out.add(new CatalogEntry(p.getFileName().toString(), "локальный файл", p, "")));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static List<CatalogEntry> presetCatalog() {
        List<CatalogEntry> out = new ArrayList<>();
        String[] names = {"Steve", "Alex", "Notch", "Dream", "Technoblade", "Herobrine", "jeb_", "Dinnerbone", "xQc", "Ariana"};
        for (String n : names) out.add(new CatalogEntry(n, "MC-Heads / Minotar", null, n));
        return out;
    }

    private static boolean validPng(Path p) {
        try {
            byte[] b = Files.readAllBytes(p);
            if (b.length < 24) return false;
            if ((b[0] & 0xFF) != 0x89 || b[1] != 'P' || b[2] != 'N' || b[3] != 'G') return false;
            int w = ((b[16] & 0xFF) << 24) | ((b[17] & 0xFF) << 16) | ((b[18] & 0xFF) << 8) | (b[19] & 0xFF);
            int h = ((b[20] & 0xFF) << 24) | ((b[21] & 0xFF) << 16) | ((b[22] & 0xFF) << 8) | (b[23] & 0xFF);
            return w >= 64 && (h == 32 || h == 64);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean selectFile(Path file, String sourceLabel) {
        try {
            Files.createDirectories(skinsDir());
            Path dest = file;
            if (!file.toAbsolutePath().normalize().startsWith(skinsDir().toAbsolutePath().normalize())) {
                String name = file.getFileName().toString().replaceAll("[^A-Za-z0-9_.-]", "_");
                dest = skinsDir().resolve(name);
                Files.copy(file, dest, StandardCopyOption.REPLACE_EXISTING);
            }
            if (!validPng(dest)) return false;
            selectedFile = dest;
            Files.writeString(selectedFileTxt(), dest.getFileName().toString(), StandardCharsets.UTF_8);
            textures = null; // перезагрузится в tick()
            loading = true;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void clearSelection() {
        selectedFile = null;
        textures = null;
        loading = false;
        try {
            Files.deleteIfExists(selectedFileTxt());
        } catch (Throwable ignored) {
        }
    }

    public static String downloadByNick(String nick) throws Exception {
        String clean = nick.trim().replaceAll("[^A-Za-z0-9_]", "");
        if (clean.isEmpty() || clean.length() > 16) throw new IllegalArgumentException("ник 1–16 символов (A-Z, 0-9, _)");
        Exception last = null;
        for (String base : new String[]{"https://mc-heads.net/skin/", "https://minotar.net/skin/"}) {
            try {
                Path dir = skinsDir();
                Files.createDirectories(dir);
                Path dest = dir.resolve(clean.toLowerCase(Locale.ROOT) + ".png");
                downloadTo(base + clean, dest);
                if (!validPng(dest)) throw new IllegalStateException("сервер вернул не PNG 64x64");
                if (selectFile(dest, "MC-Heads / Minotar · " + clean)) return clean;
                throw new IllegalStateException("не удалось выбрать скин");
            } catch (Exception e) {
                last = e;
            }
        }
        throw last != null ? last : new IllegalStateException("не удалось скачать скин");
    }

    public static String downloadByUrl(String url) throws Exception {
        String u = url.trim();
        if (!u.startsWith("http://") && !u.startsWith("https://")) throw new IllegalArgumentException("нужна ссылка http(s)://...png");
        String base = u.substring(u.lastIndexOf('/') + 1);
        if (base.isBlank()) base = "downloaded.png";
        base = base.replaceAll("[^A-Za-z0-9_.-]", "_");
        if (!base.toLowerCase(Locale.ROOT).endsWith(".png")) base += ".png";
        Path dest = skinsDir().resolve(base);
        Files.createDirectories(skinsDir());
        downloadTo(u, dest);
        if (!validPng(dest)) throw new IllegalStateException("файл не похож на PNG 64x64");
        if (!selectFile(dest, "URL")) throw new IllegalStateException("не удалось выбрать скин");
        return base;
    }

    private static void downloadTo(String url, Path dest) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "MukhosranskClient/2.3.5");
        int code = c.getResponseCode();
        if (code < 200 || code >= 300) {
            c.disconnect();
            throw new IllegalStateException("HTTP " + code);
        }
        try (InputStream in = c.getInputStream()) {
            Files.copy(in, dest, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            c.disconnect();
        }
    }

    /** Вызывается каждый клиентский тик: регистрирует PNG как динамическую текстуру. */
    public static void tick(MinecraftClient mc) {
        if (mc == null || mc.getTextureManager() == null) return;
        processRemote(mc);
        long now = System.currentTimeMillis();
        if (!loading && textures != null && now - lastCheck < 1500) return;
        lastCheck = now;
        try {
            if (selectedFile == null) {
                // мог быть выбран файл, но init ещё не прочитал skin.txt — пробуем
                Path txt = selectedFileTxt();
                if (Files.isRegularFile(txt)) {
                    String name = Files.readString(txt, StandardCharsets.UTF_8).trim();
                    if (!name.isEmpty()) {
                        Path p = skinsDir().resolve(name);
                        if (Files.isRegularFile(p)) { selectedFile = p; loading = true; }
                    }
                }
            }
            if (selectedFile == null || textures != null || !loading) {
                if (!loading) return;
            }
            if (!Files.isRegularFile(selectedFile)) {
                selectedFile = null;
                textures = null;
                loading = false;
                return;
            }
            NativeImage img;
            try (InputStream in = Files.newInputStream(selectedFile)) {
                img = NativeImage.read(in);
            }
            NativeImageBackedTexture tex = new NativeImageBackedTexture(() -> "mukhosransk-skin", img);
            mc.getTextureManager().registerTexture(SKIN_TEX, tex);
            // Важно: texturePath должен совпадать с идентификатором динамической текстуры,
            // иначе рендер игрока ищет несуществующий realvisuals:textures/skin/custom.png.
            SkinTextures st = new SkinTextures(new AssetInfo.TextureAssetInfo(SKIN_TEX, SKIN_TEX), null, null, PlayerSkinType.WIDE, false);
            textures = st;
            loading = false;
        } catch (Throwable t) {
            com.realvisuals.MukhosranskClient.LOGGER.warn("[Мухосранск клиент] Не удалось применить скин: {}", t.toString());
            textures = null;
            loading = false;
        }
    }
}
