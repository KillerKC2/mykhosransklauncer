package com.realvisuals.mixin;

import com.realvisuals.core.AdminConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Локальное (чисто визуальное) время суток: подменяет World.getTimeOfDay() только для клиентского мира,
 * когда в админ-меню включено «Своё локальное время». Небо, солнце, луна и освещение меняются только у клиента.
 * Цели в intermediary-именах (remap = false): class_1937 = World, method_8532()J = getTimeOfDay.
 */
@Mixin(targets = "net/minecraft/class_1937", remap = false)
public abstract class WorldTimeMixin {
    @Inject(method = "method_8532()J", at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$timeOfDay(CallbackInfoReturnable<Long> cir) {
        World self = (World) (Object) this;
        if (!(self instanceof ClientWorld)) return;
        if (!AdminConfig.localTimeEnabled) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.world == self) {
            cir.setReturnValue((long) AdminConfig.localTime);
        }
    }
}
