package com.realvisuals.core;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.gui.HackFx;

import java.util.Locale;

/**
 * Класс ключа, переданный лаунчером через -Dmukhosransk.role=...
 * player    — обычный игрок: только базовые функции клиента, без консоли, разработки и чит-режима;
 * developer — инструменты разработчика (админ-режим, браузер, Python, прокси и т.д.) + консоль;
 * cheat     — чит-режим (категория HACK, HackFx, ИИ) + консоль;
 * tester    — всё сразу (разработка + чит-режим + консоль);
 * admin     — всё сразу (админ-ключ: разработка + чит-режим + консоль).
 */
public final class LicenseRole {
    public static final String PLAYER = "player";
    public static final String DEVELOPER = "developer";
    public static final String CHEAT = "cheat";
    public static final String TESTER = "tester";
    public static final String ADMIN = "admin";

    private static final String ROLE = normalize(System.getProperty("mukhosransk.role", "player"));

    private LicenseRole() {
    }

    public static String normalize(String raw) {
        String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        switch (s) {
            case "admin", "админ", "админ-ключ", "admin-key":
                return ADMIN;
            case "developer", "dev", "разработчик":
                return DEVELOPER;
            case "cheat", "чит", "чит-ключ":
                return CHEAT;
            case "tester", "test", "тестер":
                return TESTER;
            default:
                return PLAYER;
        }
    }

    public static String current() {
        return ROLE;
    }

    public static boolean isAdmin() {
        return ADMIN.equals(ROLE);
    }

    public static boolean isDeveloper() {
        return DEVELOPER.equals(ROLE) || TESTER.equals(ROLE) || ADMIN.equals(ROLE);
    }

    public static boolean isCheat() {
        return CHEAT.equals(ROLE) || TESTER.equals(ROLE) || ADMIN.equals(ROLE);
    }

    public static boolean isTester() {
        return TESTER.equals(ROLE) || ADMIN.equals(ROLE);
    }

    /** Консоль в меню доступна разработчику, чит-ключу, тестеру и админу; игроку — нет. */
    public static boolean canUseConsole() {
        return isDeveloper() || isCheat();
    }

    public static String displayName(String role) {
        switch (normalize(role)) {
            case DEVELOPER:
                return "Разработчик";
            case CHEAT:
                return "Чит-ключ";
            case TESTER:
                return "Тестер";
            case ADMIN:
                return "Админ";
            default:
                return "Игрок";
        }
    }

    public static String displayName() {
        return displayName(ROLE);
    }

    /**
     * Применяет права класса ключа к настройкам клиента.
     * Вызывается после загрузки конфига; конфиг не может повысить класс ключа.
     */
    public static void enforce() {
        boolean dev = isDeveloper();
        boolean cheat = isCheat();

        AdminConfig.adminMode = dev;
        AdminConfig.hackMode = cheat;
        AdminConfig.consoleOpen = canUseConsole();

        if (!dev) {
            AdminConfig.localTimeEnabled = false;
            AdminConfig.ipBypass = false;
            AdminConfig.wings = false;
            AdminConfig.hat = false;
            AdminConfig.mask = false;
            AdminConfig.handAnim = 0;
            AdminConfig.streamerMode = false;
            AdminConfig.customSky = false;
            try {
                ProxyManager.disable();
            } catch (Throwable ignored) {
            }
        }

        if (!cheat) {
            for (Module m : ModuleManager.all()) {
                if (m.category() == Category.HACK && m.isEnabled()) {
                    try {
                        m.loadEnabled(false);
                    } catch (Throwable ignored) {
                    }
                }
            }
            HackFx.setTarget(false);
        } else {
            HackFx.setTarget(true);
        }
    }
}
