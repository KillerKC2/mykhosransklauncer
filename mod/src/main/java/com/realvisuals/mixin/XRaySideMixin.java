package com.realvisuals.mixin;

import com.realvisuals.modules.hack.HackModules;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * XRay: при включённом XRay отключает отсечение граней блоков соседями,
 * чтобы руды, окружённые скрытыми блоками, рисовались со всех сторон.
 * Цели в intermediary-именах (remap = false): class_2248 = Block,
 * method_9607(BlockState, BlockState, Direction) = shouldDrawSide (статический).
 */
@Mixin(targets = "net/minecraft/class_2248", remap = false)
public abstract class XRaySideMixin {
    @Inject(method = "method_9607(Lnet/minecraft/class_2680;Lnet/minecraft/class_2680;Lnet/minecraft/class_2350;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void mukhosransk$xraySides(BlockState state, BlockState other, Direction side, CallbackInfoReturnable<Boolean> cir) {
        if (HackModules.XRay.active()) {
            cir.setReturnValue(true);
        }
    }
}
