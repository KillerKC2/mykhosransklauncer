package com.realvisuals.mixin;

import com.realvisuals.core.AdminConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Анимации рук в первом лице: подмена ванильного смещения замаха (applySwingOffset).
 * Режимы: 1 — рука крутится при ударе, 2 — без наклона/замаха, 3 — спин-сбой (двойное вращение).
 * Цели в intermediary-именах (remap = false): class_759 = HeldItemRenderer,
 * method_3217(MatrixStack, Arm, float) = applySwingOffset, class_4587 = MatrixStack, class_1306 = Arm.
 */
@Mixin(targets = "net/minecraft/class_759", remap = false)
public abstract class HandAnimationMixin {
    @Inject(method = "method_3217(Lnet/minecraft/class_4587;Lnet/minecraft/class_1306;F)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$applySwingOffset(MatrixStack matrices, Arm arm, float swingProgress, CallbackInfo ci) {
        int mode = AdminConfig.handAnim;
        if (mode == 0) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return;

        ci.cancel();
        float p = Math.max(0f, Math.min(1f, swingProgress)) * AdminConfig.handAnimSpeed;
        if (p <= 0.0001f) return;
        int dir = arm == Arm.RIGHT ? 1 : -1;
        float arc = (float) Math.sin(Math.min(1f, swingProgress) * Math.PI);
        switch (mode) {
            case 1 -> {
                // Рука крутится вокруг своей оси на 360° за удар и слегка выносится вперёд
                matrices.translate(0.0f, -0.22f * arc, 0.12f * arc);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(dir * p * 360f));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(dir * p * 180f));
                matrices.translate(0.0f, 0.12f * arc, 0.0f);
            }
            case 2 -> {
                // Рука не наклоняется и не смещается — только едва заметный подъём
                matrices.translate(0.0f, -0.04f * arc, 0.0f);
            }
            case 3 -> {
                // Спин-сбой: быстрое вращение по двум осям
                matrices.translate(0.0f, -0.30f * p, 0.12f * p);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(dir * p * 720f));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(dir * p * 360f));
            }
            default -> {
            }
        }
    }
}
