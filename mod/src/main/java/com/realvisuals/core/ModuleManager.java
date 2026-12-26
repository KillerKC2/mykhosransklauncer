package com.realvisuals.core;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.ModuleMeta;
import com.realvisuals.gui.ClickGuiScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ModuleManager {
    private static final Logger LOG = LoggerFactory.getLogger("Мухосранск клиент");
    private static final Map<String, Module> MODULES = new LinkedHashMap<>();
    private static final Map<Module, ModuleMeta> META = new IdentityHashMap<>();
    private static final Set<String> WARNED_DUPLICATES = new java.util.HashSet<>();

    private ModuleManager() {
    }

    public static void register(Module module) {
        register(module, ModuleMeta.builtin());
    }

    public static void register(Module module, ModuleMeta meta) {
        if (MODULES.containsKey(module.id())) {
            if (WARNED_DUPLICATES.add(module.id())) {
                LOG.warn("[Мухосранск клиент] Модуль с id '{}' уже зарегистрирован, пропускаю: {}", module.id(), module.getClass().getName());
            }
            return;
        }
        MODULES.put(module.id(), module);
        META.put(module, meta);
    }

    /** Удалить все внешние модули (перед перезагрузкой). */
    public static void unregisterExternal() {
        List<Module> toRemove = new ArrayList<>();
        for (Module m : MODULES.values()) {
            ModuleMeta meta = META.get(m);
            if (meta != null && meta.external) toRemove.add(m);
        }
        for (Module m : toRemove) {
            if (m.isEnabled()) m.onDisable();
            MODULES.remove(m.id());
            META.remove(m);
        }
    }

    public static ModuleMeta meta(Module module) {
        return META.getOrDefault(module, ModuleMeta.builtin());
    }

    public static Module byId(String id) {
        return MODULES.get(id);
    }

    public static List<Module> all() {
        return Collections.unmodifiableList(new ArrayList<>(MODULES.values()));
    }

    public static List<Module> byCategory(Category category) {
        List<Module> list = new ArrayList<>();
        for (Module m : MODULES.values()) {
            if (m.category() == category) list.add(m);
        }
        return list;
    }

    public static void onToggled(Module module, boolean enabled) {
        if (enabled) {
            Notifications.push(module.name(), "включён");
        } else {
            Notifications.push(module.name(), "выключен");
        }
        ConfigManager.save();
    }

    public static void tick(MinecraftClient client) {
        for (Module m : MODULES.values()) {
            if (!m.isEnabled()) continue;
            try {
                m.onTick(client);
            } catch (Throwable t) {
                LOG.error("[Мухосранск клиент] Ошибка в тике модуля {}", m.id(), t);
                m.setEnabled(false);
            }
        }
        Notifications.tick();
    }

    public static void renderHud(DrawContext ctx) {
        renderHud(ctx, 0f);
    }

    public static void renderHud(DrawContext ctx, float tickDelta) {
        for (Module m : MODULES.values()) {
            m.resetHudBounds();
        }
        for (Module m : MODULES.values()) {
            if (!m.isEnabled()) continue;
            var mats = ctx.getMatrices();
            mats.pushMatrix();
            try {
                m.onRenderHud(ctx, tickDelta);
            } catch (Throwable t) {
                LOG.error("[Мухосранск клиент] Ошибка в рендере модуля {}", m.id(), t);
                m.setEnabled(false);
            } finally {
                // модуль мог забыть pop после pushScale или упасть — возвращаем матрицу как было,
                // чтобы «кривая» отрисовка одного модуля не портила остальные и меню
                com.realvisuals.render.RenderUtil.resetMatrixDepth(ctx);
                try {
                    mats.popMatrix();
                } catch (Throwable ignored) {
                }
            }
        }
        Notifications.render(ctx);
    }

    /** Отрисовка HUD-фона меню (вызывается из ClickGuiScreen). */
    public static void renderHudInMenu(DrawContext ctx, float tickDelta) {
        renderHud(ctx, tickDelta);
    }

    /** Человекочитаемое имя клавиши по GLFW key code (для привязок и подсказок). */
    public static String keyName(int key) {
        if (key < 0) return "—";
        try {
            String s = org.lwjgl.glfw.GLFW.glfwGetKeyName(key, 0);
            if (s != null && !s.isEmpty()) return s.toUpperCase(java.util.Locale.ROOT);
        } catch (Throwable ignored) {
        }
        try {
            String t = net.minecraft.client.util.InputUtil.Type.KEYSYM.createFromCode(key).getLocalizedText().getString();
            if (t != null && !t.isEmpty()) return t.toUpperCase(java.util.Locale.ROOT);
        } catch (Throwable ignored) {
        }
        return "KEY " + key;
    }

    public static void openMenu(MinecraftClient client) {
        if (client.player == null) return;
        ConfigManager.save();
        client.setScreen(new ClickGuiScreen());
    }
}
