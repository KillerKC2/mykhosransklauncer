package com.realvisuals.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.Setting;
import net.minecraft.client.MinecraftClient;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Сохранение и загрузка config/realvisuals/config.json. */
public final class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static boolean loading = false;

    private ConfigManager() {
    }

    public static Path configDir() {
        Path configRoot = MinecraftClient.getInstance().runDirectory.toPath().resolve("config");
        Path dir = configRoot.resolve("mukhosransk");
        if (!Files.exists(dir)) {
            // переносим конфиг и модули со старого имени папки
            Path legacy = configRoot.resolve("realvisuals");
            if (Files.exists(legacy)) {
                try {
                    Files.move(legacy, dir);
                } catch (Exception ignored) {
                    return legacy;
                }
            }
        }
        return dir;
    }

    public static Path modulesDir() {
        return configDir().resolve("modules");
    }

    public static Path configFile() {
        return configDir().resolve("config.json");
    }

    public static void init() {
        try {
            Files.createDirectories(modulesDir());
        } catch (Exception ignored) {
        }
        load();
    }

    public static void load() {
        Path file = configFile();
        if (!Files.exists(file)) return;
        loading = true;
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            if (root.has("theme") && root.get("theme").isJsonPrimitive()) {
                com.realvisuals.gui.ThemeManager.apply(root.get("theme").getAsString());
            }
            AdminConfig.load(root);
            JsonObject modules = root.getAsJsonObject("modules");
            if (modules != null) {
                for (Module module : ModuleManager.all()) {
                    JsonElement el = modules.get(module.id());
                    if (el == null || !el.isJsonObject()) continue;
                    JsonObject mo = el.getAsJsonObject();
                    if (mo.has("enabled")) {
                        module.loadEnabled(mo.get("enabled").getAsBoolean());
                    }
                    if (mo.has("key")) {
                        try {
                            module.setKeybind(mo.get("key").getAsInt());
                        } catch (Exception ignored) {
                        }
                    }
                    // размещение HUD-виджета из редактора (позиция и масштаб)
                    JsonObject hud = mo.getAsJsonObject("hud");
                    if (hud != null) {
                        try {
                            if (hud.has("x") && hud.has("y")) {
                                module.setHudPos(hud.get("x").getAsDouble(), hud.get("y").getAsDouble());
                            }
                            if (hud.has("scale")) {
                                module.setHudScale(hud.get("scale").getAsDouble());
                            }
                        } catch (Exception ignored) {
                        }
                    }
                    JsonObject settings = mo.getAsJsonObject("settings");
                    if (settings != null) {
                        for (Setting<?> setting : module.settings()) {
                            JsonElement sv = settings.get(setting.id());
                            if (sv != null && !sv.isJsonNull()) {
                                try {
                                    setting.load(GSON.fromJson(sv, Object.class));
                                } catch (Exception ignored) {
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            com.realvisuals.MukhosranskClient.LOGGER.error("[Мухосранск клиент] Не удалось прочитать конфиг", e);
        } finally {
            loading = false;
        }
        LicenseRole.enforce();
    }

    public static void save() {
        if (loading || StreamerState.isPanic()) return;
        try {
            Files.createDirectories(configDir());
            JsonObject root = new JsonObject();
            root.addProperty("client", "Мухосранск клиент");
            root.addProperty("theme", com.realvisuals.gui.ThemeManager.currentId());
            AdminConfig.save(root);
            JsonObject modules = new JsonObject();
            for (Module module : ModuleManager.all()) {
                JsonObject mo = new JsonObject();
                mo.addProperty("enabled", module.isEnabled());
                if (module.keybind() >= 0) {
                    mo.addProperty("key", module.keybind());
                }
                JsonObject hud = new JsonObject();
                if (module.hasCustomHudPos()) {
                    hud.addProperty("x", module.hudPosX());
                    hud.addProperty("y", module.hudPosY());
                }
                if (Math.abs(module.hudScale() - 1.0) > 1e-6) {
                    hud.addProperty("scale", module.hudScale());
                }
                if (hud.size() > 0) {
                    mo.add("hud", hud);
                }
                JsonObject settings = new JsonObject();
                for (Setting<?> setting : module.settings()) {
                    settings.add(setting.id(), GSON.toJsonTree(setting.save()));
                }
                mo.add("settings", settings);
                modules.add(module.id(), mo);
            }
            root.add("modules", modules);
            Path tmp = configFile().resolveSibling("config.json.tmp");
            Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
            Files.move(tmp, configFile(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            com.realvisuals.MukhosranskClient.LOGGER.error("[Мухосранск клиент] Не удалось сохранить конфиг", e);
        }
    }
}
