package com.realvisuals.mixin;

import com.realvisuals.modules.hack.HackModules;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Увеличение хитбокса сущностей для чит-модуля Hitbox Expand:
 * Entity#getBoundingBox (class_1297, method_5829()Lnet/minecraft/class_238;) возвращает расширенный Box,
 * поэтому увеличивается и зона наведения/атаки, и отображение хитбокса по F3+B.
 */
@Mixin(targets = "net/minecraft/class_1297", remap = false)
public abstract class HitboxExpandMixin {
    @Inject(method = "method_5829()Lnet/minecraft/class_238;", at = @At("RETURN"), cancellable = true, remap = false)
    private void mukhosransk$expandHitbox(CallbackInfoReturnable<Box> cir) {
        Entity self = (Entity) (Object) this;
        Box expanded = HackModules.HitboxExpand.modify(self, cir.getReturnValue());
        if (expanded != null) {
            cir.setReturnValue(expanded);
        }
    }
}
