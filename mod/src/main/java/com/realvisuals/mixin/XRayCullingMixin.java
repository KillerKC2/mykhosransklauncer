package com.realvisuals.mixin;

import com.realvisuals.modules.hack.XRayCullingBridge;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * XRay: отключает отсечение граней у видимых руд/обломков при включённом XRay.
 * В 1.21.11 Sodium (BlockOcclusionCache.shouldDrawSide) сначала проверяет
 * neighborState.getCullingFace(...) == full cube и только потом остальное — из-за этого
 * руда в камне/незераке оставалась без граней (а древние обломки — полностью невидимы).
 * Возвращаем пустую culling-форму и запрещаем isSideInvisible, когда XRay активен.
 * Цели в intermediary-именах (remap = false): class_4970$class_4971 = AbstractBlock.AbstractBlockState,
 * method_26173(Direction)VoxelShape = getCullingFace, method_26187(BlockState, Direction)Z = isSideInvisible.
 */
@Mixin(targets = "net/minecraft/class_4970$class_4971", remap = false)
public abstract class XRayCullingMixin {
    @Inject(method = "method_26173(Lnet/minecraft/class_2350;)Lnet/minecraft/class_265;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$xrayCullingFace(Direction direction, CallbackInfoReturnable<VoxelShape> cir) {
        if (XRayCullingBridge.xrayActive()) {
            cir.setReturnValue(VoxelShapes.empty());
        }
    }

    @Inject(method = "method_26187(Lnet/minecraft/class_2680;Lnet/minecraft/class_2350;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$xraySideInvisible(BlockState neighbor, Direction direction,
                                               CallbackInfoReturnable<Boolean> cir) {
        if (XRayCullingBridge.xrayActive()) {
            cir.setReturnValue(false);
        }
    }
}
