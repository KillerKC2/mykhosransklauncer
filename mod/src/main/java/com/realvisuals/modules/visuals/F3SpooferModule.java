package com.realvisuals.modules.visuals;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;

/**
 * F3 Spoofer: в экране отладки (F3) вместо «Minecraft 1.21.11» показывает «Мухосранск клиент».
 * Работает через GameVersionDebugHudEntryMixin (подмена строки addPriorityLine).
 */
public class F3SpooferModule extends Module {
    public F3SpooferModule() {
        super("f3spoofer", "F3 Spoofer", "В экране отладки (F3) вместо «Minecraft 1.21.11» пишет «Мухосранск клиент»", Category.VISUALS);
    }

    public static boolean active() {
        var m = com.realvisuals.core.ModuleManager.byId("f3spoofer");
        return m != null && m.isEnabled();
    }

    /** Подменяет название игры в строке F3, если модуль включён. */
    public static String spoof(String line) {
        if (line == null || !active()) {
            return line;
        }
        String t = line.replace("Minecraft", "Мухосранск клиент");
        while (t.contains("  ")) {
            t = t.replace("  ", " ");
        }
        return t;
    }
}
