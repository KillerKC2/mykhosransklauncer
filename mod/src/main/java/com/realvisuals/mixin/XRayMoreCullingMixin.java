package com.realvisuals.mixin;

import com.realvisuals.modules.hack.XRayCullingBridge;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * XRay: совместимость с модом MoreCulling.
 * Когда установлен MoreCulling с включённым useBlockStateCulling, его миксин перехватывает
 * BlockOcclusionCache.shouldDrawSide у Sodium и вызывает CullingUtils.shouldDrawSideCulling,
 * который использует собственный кэш форм граней (moreculling$getFaceCullingShape) и не
 * обращается к getCullingFace/isSideInvisible. Из-за этого руды в камне/незераке снова
 * отсекались. Пока XRay активен, разрешаем отрисовку всех граней видимых блоков.
 * Цель в intermediary-именах (remap = false):
 * ca.fxco.moreculling.utils.CullingUtils.shouldDrawSideCulling(BlockState, BlockState, BlockRenderView, BlockPos, Direction, BlockPos)Z
 */
@Mixin(targets = "ca.fxco.moreculling.utils.CullingUtils", remap = false)
public abstract class XRayMoreCullingMixin {
    @Inject(method = "shouldDrawSideCulling(Lnet/minecraft/class_2680;Lnet/minecraft/class_2680;Lnet/minecraft/class_1922;Lnet/minecraft/class_2338;Lnet/minecraft/class_2350;Lnet/minecraft/class_2338;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void mukhosransk$xrayMoreCulling(BlockState state, BlockState neighborState,
                                                    BlockView world, BlockPos pos, Direction side,
                                                    BlockPos neighborPos, CallbackInfoReturnable<Boolean> cir) {
        if (XRayCullingBridge.xrayActive()) {
            cir.setReturnValue(true);
        }
    }
}
