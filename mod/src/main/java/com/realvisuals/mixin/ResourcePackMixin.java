package com.realvisuals.mixin;

import com.realvisuals.core.ResourcePackHelper;
import net.minecraft.client.network.ClientCommonNetworkHandler;
import net.minecraft.network.packet.s2c.common.ResourcePackSendS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Обход обязательных ресурспаков: при включённой функции onResourcePackSend не выполняется ванилью,
 * вместо этого открывается экран с кнопкой «Не применять».
 * Цели в intermediary-именах (remap = false): class_8673 = ClientCommonNetworkHandler,
 * method_52784(ResourcePackSendS2CPacket) = onResourcePackSend, class_2720 = ResourcePackSendS2CPacket.
 */
@Mixin(targets = "net/minecraft/class_8673", remap = false)
public abstract class ResourcePackMixin {
    @Inject(method = "method_52784(Lnet/minecraft/class_2720;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$onResourcePackSend(ResourcePackSendS2CPacket packet, CallbackInfo ci) {
        if (ResourcePackHelper.intercept(packet, (ClientCommonNetworkHandler) (Object) this)) {
            ci.cancel();
        }
    }
}
