package com.realvisuals.mixin;

import com.realvisuals.modules.hack.HackModules;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hitbox Expand: в 1.21.11 клиентский выбор цели идёт через AttackRangeComponent (дальность атаки),
 * и doAttack() проверяет isWithinRange() по hitPos. Добавляем к эффективной макс. дальности
 * ту же величину, на которую расширен хитбокс, — тогда клиентский луч дотягивается до
 * расширенного хитбокса и атака уходит на сервер.
 * Цели в intermediary-именах (remap = false): class_12392 = AttackRangeComponent,
 * method_76739(Lnet/minecraft/class_1297;)F = getEffectiveMaxRange.
 */
@Mixin(targets = "net/minecraft/class_12392", remap = false)
public abstract class HitboxRangeMixin {
    @Inject(method = "method_76739(Lnet/minecraft/class_1297;)F", at = @At("RETURN"), cancellable = true, remap = false)
    private void mukhosransk$expandAttackRange(Entity entity, CallbackInfoReturnable<Float> cir) {
        float bonus = HackModules.HitboxExpand.reachBonus();
        if (bonus > 0f) {
            cir.setReturnValue(cir.getReturnValueF() + bonus);
        }
    }
}
