package com.realvisuals.core;

import com.realvisuals.api.Module;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.List;

/**
 * Режим стримера и паника-режим для проверок на читы.
 * Паника мгновенно скрывает весь визуал и следы клиента: выключает все включённые модули
 * (HUD, ESP, косметика и внешние модули), косметику, локальное время, возвращает ванильный
 * заголовок окна и блокирует открытие меню клиента. Повторное нажатие F9 возвращает всё как было.
 * Настройки в конфиг во время паники не пишутся, чтобы не затереть сохранённое состояние.
 */
public final class StreamerState {
    private static volatile boolean panic = false;
    private static final List<String> savedIds = new ArrayList<>();
    private static boolean savedWings, savedHat, savedMask, savedTime;

    private StreamerState() {
    }

    public static boolean isPanic() {
        return panic;
    }

    public static void togglePanic() {
        setPanic(!panic);
    }

    public static void setPanic(boolean on) {
        if (on == panic) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (on) {
            savedIds.clear();
            for (Module m : ModuleManager.all()) {
                if (m.isEnabled()) {
                    savedIds.add(m.id());
                    try {
                        m.loadEnabled(false);
                    } catch (Throwable ignored) {
                    }
                }
            }
            savedWings = AdminConfig.wings;
            savedHat = AdminConfig.hat;
            savedMask = AdminConfig.mask;
            savedTime = AdminConfig.localTimeEnabled;
            AdminConfig.wings = false;
            AdminConfig.hat = false;
            AdminConfig.mask = false;
            AdminConfig.localTimeEnabled = false;
            panic = true;
            if (mc != null && mc.currentScreen instanceof com.realvisuals.gui.ClickGuiScreen) {
                mc.setScreen(null);
            }
            ClientCommands.msg("ПАНИКА: визуал, HUD, косметика и время скрыты, меню клиента заблокировано. F9 — вернуть всё.");
        } else {
            panic = false;
            for (String id : savedIds) {
                Module m = ModuleManager.byId(id);
                if (m != null) {
                    try {
                        m.loadEnabled(true);
                    } catch (Throwable ignored) {
                    }
                }
            }
            savedIds.clear();
            AdminConfig.wings = savedWings;
            AdminConfig.hat = savedHat;
            AdminConfig.mask = savedMask;
            AdminConfig.localTimeEnabled = savedTime;
            ClientCommands.msg("Паника снята: всё возвращено как было.");
        }
    }
}
