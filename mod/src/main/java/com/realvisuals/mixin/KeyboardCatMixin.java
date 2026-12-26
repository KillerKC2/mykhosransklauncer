package com.realvisuals.mixin;

import com.realvisuals.core.AdminConfig;
import com.realvisuals.gui.CatOverlay;
import net.minecraft.client.input.KeyInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Кот-стример: сообщает оверлею о нажатиях клавиш в игре. */
@Mixin(targets = "net/minecraft/class_309", remap = false)
public abstract class KeyboardCatMixin {
    @Inject(method = "method_1466(JILnet/minecraft/class_11908;)V", at = @At("HEAD"), remap = false)
    private void mukhosransk$onKey(long window, int key, KeyInput input, CallbackInfo ci) {
        if (AdminConfig.catOverlay) CatOverlay.onKey();
    }
}
