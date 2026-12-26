package com.realvisuals.mixin;

import com.realvisuals.modules.visuals.F3SpooferModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * F3 Spoofer: подменяет строку версии «Minecraft 1.21.11 (fabric)» в экране отладки (F3)
 * на «Мухосранск клиент …», когда модуль F3 Spoofer включён.
 * Цели в intermediary-именах (remap = false): class_11629 = GameVersionDebugHudEntry,
 * method_72751 = render, class_11630.method_72745 = DebugHudLines.addPriorityLine(String).
 */
@Mixin(targets = "net/minecraft/class_11629", remap = false)
public abstract class GameVersionDebugHudEntryMixin {
    @ModifyArg(method = "method_72751(Lnet/minecraft/class_11630;Lnet/minecraft/class_1937;Lnet/minecraft/class_2818;Lnet/minecraft/class_2818;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/class_11630;method_72745(Ljava/lang/String;)V"),
            index = 0, remap = false)
    private String mukhosransk$spoofF3Version(String line) {
        return F3SpooferModule.spoof(line);
    }
}
