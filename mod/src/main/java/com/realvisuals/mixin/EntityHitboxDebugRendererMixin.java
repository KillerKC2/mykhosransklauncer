package com.realvisuals.mixin;

import com.realvisuals.modules.visuals.HitboxesModule;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Перехватывает отрисовку ванильных хитбоксов (F3+B) в EntityHitboxDebugRenderer#drawHitbox
 * и, если модуль Hitboxes включён, рисует рамку/точку с настройками модуля.
 * Цели указаны в intermediary-именах (remap = false): class_12155 = EntityHitboxDebugRenderer,
 * method_75432(Entity, float, boolean) = drawHitbox.
 */
@Mixin(targets = "net/minecraft/class_12155", remap = false)
public abstract class EntityHitboxDebugRendererMixin {
    @Inject(method = "method_75432(Lnet/minecraft/class_1297;FZ)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$customHitbox(Entity entity, float tickDelta, boolean serverEntity, CallbackInfo ci) {
        HitboxesModule module = HitboxesModule.instance();
        if (module == null || !module.isEnabled() || !module.matches(entity)) {
            return; // ванильная отрисовка как есть
        }
        ci.cancel();

        Vec3d tickPos = entity.getEntityPos();
        Vec3d lerped = entity.getLerpedPos(tickDelta);
        Vec3d offset = lerped.subtract(tickPos);

        Box box = entity.getBoundingBox().offset(offset);
        double pad = module.pad();
        if (pad > 0) {
            box = box.expand(pad);
        }
        int color = module.colorArgb();
        // DrawStyle.stroked(color, strokeWidth) — цвет ARGB + толщина линий
        GizmoDrawing.box(box, DrawStyle.stroked(color, module.lineWidth()));
        if (module.showCenterPoint()) {
            GizmoDrawing.point(lerped, color, module.centerPointSize());
        }
    }
}
