package com.realvisuals.core;

import com.google.gson.Gson;
import net.minecraft.client.MinecraftClient;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Создаёт собственный ресурспак (.zip в resourcepacks) с кастомными надписями главного меню. */
public final class ResourcePackMaker {
    private ResourcePackMaker() {
    }

    public static String create(String name, String single, String multi, String options, String quit) throws Exception {
        String safe = sanitize(name);
        if (safe.isEmpty()) safe = "my-pack";
        MinecraftClient mc = MinecraftClient.getInstance();
        Path dir = mc.runDirectory.toPath().resolve("resourcepacks");
        Files.createDirectories(dir);
        Path zip = dir.resolve(safe + ".zip");
        String desc = (name == null || name.trim().isEmpty()) ? "Custom pack" : name.trim().replace("\"", "");
        Map<String, String> lang = new LinkedHashMap<>();
        if (single != null && !single.trim().isEmpty()) lang.put("menu.singleplayer", single.trim());
        if (multi != null && !multi.trim().isEmpty()) lang.put("menu.multiplayer", multi.trim());
        if (options != null && !options.trim().isEmpty()) lang.put("menu.options", options.trim());
        if (quit != null && !quit.trim().isEmpty()) lang.put("menu.quit", quit.trim());
        String langJson = new Gson().toJson(lang);

        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip.toFile()))) {
            put(z, "pack.mcmeta", "{\n  \"pack\": {\n    \"pack_format\": 75,\n    \"min_format\": 65,\n    \"max_format\": 99,\n    \"description\": \"" + desc + "\"\n  }\n}\n");
            put(z, "assets/minecraft/lang/ru_ru.json", langJson);
            put(z, "assets/minecraft/lang/en_us.json", langJson);
            BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.setColor(new Color(11, 11, 21));
            g.fillRect(0, 0, 64, 64);
            g.setColor(new Color(34, 230, 255));
            g.fillRoundRect(6, 6, 52, 52, 14, 14);
            g.setColor(new Color(16, 16, 26));
            g.fillRoundRect(10, 10, 44, 44, 10, 10);
            g.setColor(new Color(255, 138, 31));
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 38));
            g.drawString("M", 21, 46);
            g.dispose();
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(img, "png", png);
            z.putNextEntry(new ZipEntry("pack.png"));
            z.write(png.toByteArray());
            z.closeEntry();
        }
        return zip.toString();
    }

    private static void put(ZipOutputStream z, String name, String data) throws Exception {
        z.putNextEntry(new ZipEntry(name));
        z.write(data.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        z.closeEntry();
    }

    private static String sanitize(String name) {
        StringBuilder sb = new StringBuilder();
        for (char c : (name == null ? "" : name.trim()).toCharArray()) {
            if (Character.isLetterOrDigit(c) || c == '-' || c == '_') sb.append(c);
            else if (c == ' ') sb.append('_');
        }
        String s = sb.toString();
        if (s.length() > 40) s = s.substring(0, 40);
        return s;
    }
}
