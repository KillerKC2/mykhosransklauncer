package com.realvisuals.mixin;

import com.realvisuals.core.AdminConfig;
import com.realvisuals.gui.CatOverlay;
import net.minecraft.client.input.MouseInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Кот-стример: сообщает оверлею о кликах и движении мыши. */
@Mixin(targets = "net/minecraft/class_312", remap = false)
public abstract class MouseCatMixin {
    @Inject(method = "method_1601(JLnet/minecraft/class_11910;I)V", at = @At("HEAD"), remap = false)
    private void mukhosransk$onMouseButton(long window, MouseInput input, int action, CallbackInfo ci) {
        if (AdminConfig.catOverlay) CatOverlay.onMouse();
    }

    @Inject(method = "method_1600(JDD)V", at = @At("HEAD"), remap = false)
    private void mukhosransk$onCursorPos(long window, double x, double y, CallbackInfo ci) {
        if (AdminConfig.catOverlay) CatOverlay.onMouse();
    }
}
