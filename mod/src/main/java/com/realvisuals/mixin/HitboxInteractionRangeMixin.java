package com.realvisuals.mixin;

import com.realvisuals.modules.hack.HackModules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hitbox Expand: запасной путь прицеливания в 1.21.11 (когда у предмета нет AttackRangeComponent)
 * использует PlayerEntity#getEntityInteractionRange() как дальность сущностей.
 * Увеличиваем её на ту же величину, что и хитбокс.
 * Цели в intermediary-именах (remap = false): class_1657 = PlayerEntity,
 * method_55755()D = getEntityInteractionRange.
 */
@Mixin(targets = "net/minecraft/class_1657", remap = false)
public abstract class HitboxInteractionRangeMixin {
    @Inject(method = "method_55755()D", at = @At("RETURN"), cancellable = true, remap = false)
    private void mukhosransk$expandInteractionRange(CallbackInfoReturnable<Double> cir) {
        float bonus = HackModules.HitboxExpand.reachBonus();
        if (bonus > 0f) {
            cir.setReturnValue(cir.getReturnValueD() + bonus);
        }
    }
}
