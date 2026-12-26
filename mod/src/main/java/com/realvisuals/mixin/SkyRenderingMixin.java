package com.realvisuals.mixin;

import com.realvisuals.core.CustomSky;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.state.SkyRenderState;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Кастомное небо из ресурспака: после расчёта SkyRenderState подменяет цвет неба и зари
 * на цвета из assets/realvisuals/sky/sky.json (анимированные кадры).
 * Intermediary: class_9975 = SkyRendering, method_74926(ClientWorld,float,Camera,SkyRenderState) = updateRenderState.
 */
@Mixin(targets = "net/minecraft/class_9975", remap = false)
public abstract class SkyRenderingMixin {
    @Inject(method = "method_74926(Lnet/minecraft/class_638;FLnet/minecraft/class_4184;Lnet/minecraft/class_12076;)V",
            at = @At("TAIL"), remap = false)
    private void mukhosransk$customSky(ClientWorld world, float tickDelta, Camera camera, SkyRenderState state, CallbackInfo ci) {
        if (state == null) return;
        try {
            if (!CustomSky.active()) return;
            state.skyColor = CustomSky.topColor();
            state.sunriseAndSunsetColor = CustomSky.horizonColor();
        } catch (Throwable ignored) {
        }
    }
}
