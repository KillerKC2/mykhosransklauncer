package com.realvisuals.mixin;

import com.realvisuals.modules.hack.HackModules;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * XRay (универсально для ванильного рендера и Sodium): при включённом XRay скрытые блоки
 * возвращают BlockRenderType.INVISIBLE, поэтому ни ванильный SectionBuilder, ни Sodium
 * (ChunkBuilderMeshingTask) не строят для них геометрию.
 * Цели в intermediary-именах (remap = false): class_4970$class_4971 = AbstractBlock.AbstractBlockState
 * (именно там объявлен getRenderType), method_26217()Lnet/minecraft/class_2464; = getRenderType.
 */
@Mixin(targets = "net/minecraft/class_4970$class_4971", remap = false)
public abstract class XRayRenderTypeMixin {
    @Inject(method = "method_26217()Lnet/minecraft/class_2464;", at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$xrayRenderType(CallbackInfoReturnable<BlockRenderType> cir) {
        if (!HackModules.XRay.active()) return;
        Object raw = (Object) this;
        if (!(raw instanceof BlockState)) {
            // на всякий случай: для не-BlockState состояний ничего не скрываем
            return;
        }
        BlockState self = (BlockState) raw;
        if (!HackModules.XRay.visible(self)) {
            cir.setReturnValue(BlockRenderType.INVISIBLE);
        }
    }
}
