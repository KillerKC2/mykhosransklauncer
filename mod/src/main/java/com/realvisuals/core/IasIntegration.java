package com.realvisuals.core;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

/** Интеграция с In-Game Account Switcher (IAS): открытие экрана аккаунтов из нашего меню. */
public final class IasIntegration {
    private IasIntegration() {
    }

    public static boolean available() {
        try {
            return FabricLoader.getInstance().isModLoaded("ias");
        } catch (Throwable t) {
            return false;
        }
    }

    /** Открывает AccountScreen из IAS. @return false, если IAS недоступен или API не сработал. */
    public static boolean openAccounts(Screen parent) {
        if (!available()) return false;
        try {
            Class<?> cls = Class.forName("ru.vidtu.ias.screen.AccountScreen");
            Object screen = cls.getConstructor(Screen.class).newInstance(parent);
            MinecraftClient.getInstance().setScreen((Screen) screen);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
