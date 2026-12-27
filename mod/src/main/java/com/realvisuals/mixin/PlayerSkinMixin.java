package com.realvisuals.mixin;

import com.realvisuals.core.SkinManager;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Подменяет скин игрока: локальному — выбранный в лаунчере/меню, остальным —
 * загруженный с сервера скинов по нику.
 * Intermediary: class_742 = AbstractClientPlayerEntity, method_52814()Lnet/minecraft/class_8685; = getSkin().
 */
@Mixin(targets = "net/minecraft/class_742", remap = false)
public abstract class PlayerSkinMixin {
    @Inject(method = "method_52814()Lnet/minecraft/class_8685;", at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$customSkin(CallbackInfoReturnable<SkinTextures> cir) {
        try {
            SkinTextures st = SkinManager.skinFor((AbstractClientPlayerEntity) (Object) this);
            if (st != null) cir.setReturnValue(st);
        } catch (Throwable ignored) {
        }
    }
}
