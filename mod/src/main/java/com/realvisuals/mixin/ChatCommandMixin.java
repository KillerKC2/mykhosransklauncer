package com.realvisuals.mixin;

import com.realvisuals.core.ClientCommands;
import net.minecraft.client.gui.screen.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Перехват отправки сообщения из чата: клиентские команды (.adminmode, .usermode и др.)
 * обрабатываются локально и не уходят на сервер.
 * Цели в intermediary-именах (remap = false): class_408 = ChatScreen, method_44056(String, boolean) = sendMessage.
 */
@Mixin(targets = "net/minecraft/class_408", remap = false)
public abstract class ChatCommandMixin {
    @Inject(method = "method_44056(Ljava/lang/String;Z)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$sendMessage(String message, boolean addToHistory, CallbackInfo ci) {
        if (ClientCommands.handle(message)) {
            ci.cancel();
        }
    }
}
