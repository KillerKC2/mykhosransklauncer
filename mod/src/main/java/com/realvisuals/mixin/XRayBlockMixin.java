package com.realvisuals.mixin;

import com.realvisuals.modules.hack.HackModules;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.model.BlockModelPart;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * XRay: при включённом модуле XRay отменяет отрисовку (мешинг) всех блоков, кроме выбранных руд/сундуков,
 * и скрывает жидкости.
 * Цели в intermediary-именах (remap = false): class_776 = BlockRenderManager,
 * method_3355(BlockState, BlockPos, BlockRenderView, MatrixStack, VertexConsumer, boolean, List) = renderBlock,
 * method_3352(BlockPos, BlockRenderView, VertexConsumer, BlockState, FluidState) = renderFluid.
 */
@Mixin(targets = "net/minecraft/class_776", remap = false)
public abstract class XRayBlockMixin {
    @Inject(method = "method_3355(Lnet/minecraft/class_2680;Lnet/minecraft/class_2338;Lnet/minecraft/class_1920;Lnet/minecraft/class_4587;Lnet/minecraft/class_4588;ZLjava/util/List;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$xrayBlock(BlockState state, BlockPos pos, BlockRenderView world, MatrixStack matrices,
                                       VertexConsumer vertexConsumer, boolean cull, List<BlockModelPart> modelParts,
                                       CallbackInfo ci) {
        if (HackModules.XRay.active() && !HackModules.XRay.visible(state)) {
            ci.cancel();
        }
    }

    @Inject(method = "method_3352(Lnet/minecraft/class_2338;Lnet/minecraft/class_1920;Lnet/minecraft/class_4588;Lnet/minecraft/class_2680;Lnet/minecraft/class_3610;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$xrayFluid(BlockPos pos, BlockRenderView world, VertexConsumer vertexConsumer,
                                       BlockState state, FluidState fluid, CallbackInfo ci) {
        if (HackModules.XRay.active()) {
            ci.cancel();
        }
    }
}
