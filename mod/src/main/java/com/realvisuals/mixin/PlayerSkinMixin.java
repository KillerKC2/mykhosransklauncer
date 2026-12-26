package com.realvisuals.mixin;

import com.realvisuals.core.SkinManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.SkinTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Подменяет скин локального игрока на выбранный в системе скинов клиента.
 * Intermediary: class_742 = AbstractClientPlayerEntity, method_52814()Lnet/minecraft/class_8685; = getSkin().
 */
@Mixin(targets = "net/minecraft/class_742", remap = false)
public abstract class PlayerSkinMixin {
    @Inject(method = "method_52814()Lnet/minecraft/class_8685;", at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$customSkin(CallbackInfoReturnable<SkinTextures> cir) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || (Object) this != mc.player) return;
        try {
            SkinTextures st = SkinManager.current();
            if (st != null) cir.setReturnValue(st);
        } catch (Throwable ignored) {
        }
    }
}
