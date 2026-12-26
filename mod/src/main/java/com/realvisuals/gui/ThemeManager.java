package com.realvisuals.gui;

import java.util.ArrayList;
import java.util.List;

/** Пресеты тем интерфейса: переключаются в меню (Configs → Тема) и сохраняются в конфиге. */
public final class ThemeManager {
    public static final class Preset {
        public final String id;
        public final String name;
        final int accent, accentDark, bgWindow, bgSidebar, bgCard, bgCardHover, bgElement, bgElementHover, border, track, onDark;

        Preset(String id, String name, int accent, int accentDark, int bgWindow, int bgSidebar, int bgCard, int bgCardHover,
               int bgElement, int bgElementHover, int border, int track, int onDark) {
            this.id = id;
            this.name = name;
            this.accent = accent;
            this.accentDark = accentDark;
            this.bgWindow = bgWindow;
            this.bgSidebar = bgSidebar;
            this.bgCard = bgCard;
            this.bgCardHover = bgCardHover;
            this.bgElement = bgElement;
            this.bgElementHover = bgElementHover;
            this.border = border;
            this.track = track;
            this.onDark = onDark;
        }

        void apply() {
            Theme.ACCENT = accent;
            Theme.ACCENT_DARK = accentDark;
            Theme.BG_WINDOW = bgWindow;
            Theme.BG_SIDEBAR = bgSidebar;
            Theme.BG_CARD = bgCard;
            Theme.BG_CARD_HOVER = bgCardHover;
            Theme.BG_ELEMENT = bgElement;
            Theme.BG_ELEMENT_HOVER = bgElementHover;
            Theme.BORDER = border;
            Theme.TRACK = track;
            Theme.ON_DARK = onDark;
        }
    }

    private static final List<Preset> PRESETS = new ArrayList<>();
    private static int current = 0;

    static {
        // id, name, accent, accentDark, bgWindow, bgSidebar, bgCard, bgCardHover, bgElement, bgElementHover, border, track, onDark
        PRESETS.add(new Preset("orange", "Orange", 0xFFFF8A1F, 0xFFB35A0A, 0xF6131317, 0xF60F0F13, 0xFF1C1C22, 0xFF23232B, 0xFF24242C, 0xFF2E2E38, 0xFF2A2A33, 0xFF2A2A33, 0xFF141418));
        PRESETS.add(new Preset("violet", "Violet", 0xFF9B6BFF, 0xFF5B3FB8, 0xF615131E, 0xF6110F18, 0xFF1E1B2A, 0xFF272336, 0xFF272336, 0xFF322D45, 0xFF2F2A40, 0xFF2C283C, 0xFF120F1C));
        PRESETS.add(new Preset("cyan", "Cyan", 0xFF35D0E0, 0xFF1B7F8A, 0xF6101618, 0xF60C1113, 0xFF182226, 0xFF1F2C31, 0xFF1F2C31, 0xFF283940, 0xFF24343A, 0xFF203036, 0xFF081417));
        PRESETS.add(new Preset("crimson", "Crimson", 0xFFFF4D6D, 0xFFB02A44, 0xF6171114, 0xF6120D0F, 0xFF241A1E, 0xFF2E2126, 0xFF2E2126, 0xFF3B2A31, 0xFF3A2830, 0xFF33242B, 0xFF190C10));
        PRESETS.add(new Preset("midnight", "Midnight", 0xFF4D8DFF, 0xFF2B5BB8, 0xF6101420, 0xF60C101A, 0xFF192032, 0xFF202A42, 0xFF202A42, 0xFF2A3653, 0xFF26314D, 0xFF232E48, 0xFF0A1124));
        PRESETS.add(new Preset("mono", "Mono", 0xFFE8E8EC, 0xFF8A8A92, 0xF6131315, 0xF60F0F11, 0xFF1C1C1F, 0xFF252529, 0xFF252529, 0xFF303036, 0xFF2E2E33, 0xFF2A2A2E, 0xFF121214));
    }

    private ThemeManager() {
    }

    public static List<Preset> presets() {
        return PRESETS;
    }

    public static Preset current() {
        return PRESETS.get(current);
    }

    public static int index() {
        return current;
    }

    public static String currentId() {
        return current().id;
    }

    public static void apply(String id) {
        for (int i = 0; i < PRESETS.size(); i++) {
            if (PRESETS.get(i).id.equalsIgnoreCase(id)) {
                current = i;
                PRESETS.get(i).apply();
                return;
            }
        }
    }

    /** Переключить тему на следующую по кругу. */
    public static void next() {
        current = (current + 1) % PRESETS.size();
        PRESETS.get(current).apply();
    }
}
