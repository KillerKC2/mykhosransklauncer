package com.realvisuals.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Кастомное небо из ресурспака (упрощённый аналог OptiFine custom sky для Fabric).
 * Ресурспак кладёт файл assets/realvisuals/sky/sky.json:
 * {
 *   "enabled": true,
 *   "frames": [
 *     {"top": "#0A1030", "horizon": "#4A7CFF", "duration": 8},
 *     ...
 *   ]
 * }
 * Цвета плавно интерполируются по кругу; небо и заря окрашиваются в цвета кадров.
 */
public final class CustomSky {
    private record Frame(int top, int horizon, float duration) {
    }

    private static volatile List<Frame> frames = List.of();
    private static volatile boolean packEnabled = true;
    private static long lastScan = 0L;
    private static String sourcePack = "";

    private CustomSky() {
    }

    public static String sourcePack() {
        return sourcePack;
    }

    private static int parseColor(String s, int def) {
        if (s == null) return def;
        try {
            String h = s.trim();
            if (h.startsWith("#")) h = h.substring(1);
            if (h.length() == 6) h = "FF" + h;
            return (int) Long.parseLong(h, 16);
        } catch (Throwable t) {
            return def;
        }
    }

    public static synchronized void reloadIfNeeded() {
        long now = System.currentTimeMillis();
        if (now - lastScan < 1500L) return;
        lastScan = now;
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null) return;
            Path dir = mc.runDirectory.toPath().resolve("resourcepacks");
            if (!Files.isDirectory(dir)) return;
            List<Path> packs;
            try (var stream = Files.list(dir)) {
                packs = stream.filter(p -> p.toString().toLowerCase().endsWith(".zip"))
                        .sorted(Comparator.comparingLong(CustomSky::mtime)).toList();
            }
            for (int i = packs.size() - 1; i >= 0; i--) {
                Path zip = packs.get(i);
                try (ZipFile zf = new ZipFile(zip.toFile())) {
                    ZipEntry entry = zf.getEntry("assets/realvisuals/sky/sky.json");
                    if (entry == null) continue;
                    String json;
                    try (InputStream in = zf.getInputStream(entry)) {
                        json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                    }
                    JsonObject root = JsonParser.parseString(json).getAsJsonObject();
                    if (root.has("enabled") && !root.get("enabled").getAsBoolean()) continue;
                    List<Frame> list = new ArrayList<>();
                    if (root.has("frames") && root.get("frames").isJsonArray()) {
                        JsonArray arr = root.getAsJsonArray("frames");
                        for (JsonElement el : arr) {
                            if (!el.isJsonObject()) continue;
                            JsonObject o = el.getAsJsonObject();
                            int top = parseColor(o.has("top") ? o.get("top").getAsString() : null, 0xFF0A1030);
                            int hor = parseColor(o.has("horizon") ? o.get("horizon").getAsString() : null, 0xFF4A7CFF);
                            float dur = o.has("duration") ? o.get("duration").getAsFloat() : 6f;
                            if (dur < 0.2f) dur = 0.2f;
                            list.add(new Frame(top, hor, dur));
                        }
                    }
                    if (!list.isEmpty()) {
                        frames = list;
                        packEnabled = true;
                        sourcePack = zip.getFileName().toString();
                        return;
                    }
                } catch (Throwable ignored) {
                }
            }
            frames = List.of();
            sourcePack = "";
        } catch (Throwable ignored) {
        }
    }

    private static long mtime(Path p) {
        try {
            return Files.getLastModifiedTime(p).toMillis();
        } catch (Throwable t) {
            return 0L;
        }
    }

    public static boolean active() {
        if (!LicenseRole.isDeveloper()) return false;
        if (!AdminConfig.customSky) return false;
        reloadIfNeeded();
        return packEnabled && !frames.isEmpty();
    }

    private static int lerpColor(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    private static Frame frameAt(float seconds) {
        List<Frame> list = frames;
        if (list.isEmpty()) return null;
        float total = 0f;
        for (Frame f : list) total += f.duration();
        if (total <= 0f) return list.get(0);
        float t = seconds % total;
        if (t < 0) t += total;
        int idx = 0;
        while (idx < list.size()) {
            Frame f = list.get(idx);
            if (t <= f.duration()) {
                Frame next = list.get((idx + 1) % list.size());
                float k = t / f.duration();
                // плавная интерполяция к следующему кадру (ease)
                k = k * k * (3f - 2f * k);
                return new Frame(lerpColor(f.top(), next.top(), k), lerpColor(f.horizon(), next.horizon(), k), f.duration());
            }
            t -= f.duration();
            idx++;
        }
        return list.get(0);
    }

    public static int topColor() {
        reloadIfNeeded();
        Frame f = frameAt((System.currentTimeMillis() % 3600000L) / 1000f);
        return f == null ? 0 : (0xFF000000 | (f.top() & 0xFFFFFF));
    }

    public static int horizonColor() {
        reloadIfNeeded();
        Frame f = frameAt((System.currentTimeMillis() % 3600000L) / 1000f);
        return f == null ? 0 : (0xFF000000 | (f.horizon() & 0xFFFFFF));
    }
}
