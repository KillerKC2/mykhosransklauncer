package com.realvisuals.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Система конфигов-профилей: сохранение/загрузка/удаление профилей в config/mukhosransk/profiles. */
public final class ConfigProfiles {
    private ConfigProfiles() {
    }

    public static Path dir() {
        return ConfigManager.configDir().resolve("profiles");
    }

    private static String sanitize(String name) {
        StringBuilder sb = new StringBuilder();
        for (char c : (name == null ? "" : name.trim()).toCharArray()) {
            if (Character.isLetterOrDigit(c) || c == '-' || c == '_') sb.append(c);
            else if (c == ' ') sb.append('_');
        }
        String s = sb.toString();
        if (s.isEmpty()) s = "profile";
        if (s.length() > 40) s = s.substring(0, 40);
        return s;
    }

    public static List<String> list() {
        List<String> out = new ArrayList<>();
        Path d = dir();
        if (!Files.isDirectory(d)) return out;
        try (Stream<Path> s = Files.list(d)) {
            s.filter(Files::isRegularFile).forEach(p -> {
                String n = p.getFileName().toString();
                if (n.toLowerCase(Locale.ROOT).endsWith(".json")) {
                    out.add(n.substring(0, n.length() - 5));
                }
            });
        } catch (Exception ignored) {
        }
        Collections.sort(out);
        return out;
    }

    public static boolean save(String name) {
        try {
            Files.createDirectories(dir());
            ConfigManager.save();
            Path dst = dir().resolve(sanitize(name) + ".json");
            Files.copy(ConfigManager.configFile(), dst, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean load(String name) {
        try {
            Path src = dir().resolve(sanitize(name) + ".json");
            if (!Files.exists(src)) return false;
            Files.copy(src, ConfigManager.configFile(), StandardCopyOption.REPLACE_EXISTING);
            ConfigManager.load();
            ConfigManager.save();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean delete(String name) {
        try {
            return Files.deleteIfExists(dir().resolve(sanitize(name) + ".json"));
        } catch (Exception e) {
            return false;
        }
    }
}
