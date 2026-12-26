package com.realvisuals.mixin;

import com.realvisuals.core.StreamerState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Заголовок окна Minecraft (когда игра не в полноэкранном режиме):
 * вместо «Minecraft 1.21.11» / «Minecraft* 1.21.11 - …» — «Мухосранск клиент …».
 * Цели в intermediary-именах (remap = false): class_1041 = Window, method_24286(String)V = setTitle.
 */
@Mixin(targets = "net/minecraft/class_1041", remap = false)
public abstract class WindowTitleMixin {
    @ModifyVariable(method = "method_24286(Ljava/lang/String;)V", at = @At("HEAD"), argsOnly = true, remap = false)
    private String mukhosransk$windowTitle(String title) {
        if (title == null) {
            return null;
        }
        // Паника-режим для проверок: возвращаем ванильный заголовок без следов клиента
        if (StreamerState.isPanic()) {
            return title;
        }
        String t = title.replace("Minecraft", "Мухосранск клиент");
        t = t.replace("(Fabric)", "").replace("Fabric", "");
        while (t.contains("  ")) {
            t = t.replace("  ", " ");
        }
        t = t.trim();
        if (t.endsWith("-")) {
            t = t.substring(0, t.length() - 1).trim();
        }
        return t;
    }
}
