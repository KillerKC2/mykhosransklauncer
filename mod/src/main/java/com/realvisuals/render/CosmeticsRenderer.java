package com.realvisuals.render;

import com.realvisuals.core.AdminConfig;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.texture.ResourceTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

/**
 * Косметика (крылья, шляпа, маска): рисуется через НОВУЮ очередь команд 1.21.11
 * (WorldRenderEvents.AFTER_ENTITIES -> OrderedRenderCommandQueue.submitCustom + RenderLayers.entityTranslucent).
 * Старый конвейер consumers() в 1.21.11 не гарантирует отрисовку произвольных слоёв — поэтому косметика не была видна.
 */
public final class CosmeticsRenderer {
    private static final Identifier WINGS = Identifier.of("realvisuals", "textures/cosmetics/wings.png");
    private static final Identifier HAT = Identifier.of("realvisuals", "textures/cosmetics/hat.png");
    private static final Identifier MASK = Identifier.of("realvisuals", "textures/cosmetics/mask.png");
    private static final int FULL_BRIGHT = 0x00F000F0;
    private static volatile boolean texturesRegistered = false;

    private CosmeticsRenderer() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(CosmeticsRenderer::afterEntities);
    }

    private static void ensureTextures(MinecraftClient mc) {
        if (texturesRegistered) return;
        try {
            // registerTexture(Identifier, ReloadableTexture) сразу загружает текстуру и создаёт GL-вью;
            // однопараметрический registerTexture(Identifier) только кладёт ResourceTexture в карту без загрузки,
            // из-за чего рендер падал с «Texture view does not exist».
            mc.getTextureManager().registerTexture(WINGS, new ResourceTexture(WINGS));
            mc.getTextureManager().registerTexture(HAT, new ResourceTexture(HAT));
            mc.getTextureManager().registerTexture(MASK, new ResourceTexture(MASK));
            texturesRegistered = true;
        } catch (Throwable t) {
            com.realvisuals.RealLyVisualsClient.LOGGER.warn("[Мухосранск клиент] Не удалось загрузить текстуры косметики: {}", t.toString());
        }
    }

    private static void afterEntities(WorldRenderContext ctx) {
        if (!AdminConfig.wings && !AdminConfig.hat && !AdminConfig.mask) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;
        ClientPlayerEntity player = mc.player;
        if (player == null || player.isSpectator()) return;
        OrderedRenderCommandQueue queue = ctx.commandQueue();
        if (queue == null) return;
        ensureTextures(mc);

        float tickDelta = mc.getRenderTickCounter().getTickProgress(true);
        Vec3d camPos = mc.gameRenderer.getCamera().getCameraPos();
        Vec3d feet = player.getLerpedPos(tickDelta).subtract(camPos);
        float yaw = player.getLerpedYaw(tickDelta);
        float flap = (float) Math.sin(System.currentTimeMillis() / 170.0) * 0.07f;

        MatrixStack matrices = ctx.matrices();
        matrices.push();
        try {
            matrices.translate(feet.x, feet.y, feet.z);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
            if (AdminConfig.wings) {
                RenderLayer layer = RenderLayers.entityTranslucent(WINGS);
                queue.submitCustom(matrices, layer, (entry, vc) -> {
                    drawWing(entry, vc, 1f, flap);
                    drawWing(entry, vc, -1f, flap);
                });
            }
            if (AdminConfig.hat) {
                RenderLayer layer = RenderLayers.entityTranslucent(HAT);
                float y0 = 1.74f, y1 = 2.14f, r = 0.36f;
                queue.submitCustom(matrices, layer, (entry, vc) -> {
                    emitBoth(entry, vc, -r, y0, 0f, -r, y1, 0f, r, y1, 0f, r, y0, 0f);
                    emitBoth(entry, vc, 0f, y0, -r, 0f, y1, -r, 0f, y1, r, 0f, y0, r);
                });
            }
            if (AdminConfig.mask) {
                RenderLayer layer = RenderLayers.entityTranslucent(MASK);
                float z = 0.145f, x = 0.16f, y0 = 1.42f, y1 = 1.76f;
                queue.submitCustom(matrices, layer, (entry, vc) -> emitBoth(entry, vc, -x, y0, z, -x, y1, z, x, y1, z, x, y0, z));
            }
        } finally {
            matrices.pop();
        }
    }

    private static void drawWing(MatrixStack.Entry entry, VertexConsumer vc, float side, float flap) {
        float rx = 0.05f * side;
        float ryTop = 1.38f, ryBot = 0.98f;
        float tx = 0.78f * side;
        float tyTop = 1.62f + flap;
        float tyBot = 0.82f + flap * 0.6f;
        float rootZ = -0.14f;
        float tipZ = -0.46f;
        emitBoth(entry, vc, rx, ryBot, rootZ, rx, ryTop, rootZ, tx, tyTop, tipZ, tx, tyBot, tipZ);
    }

    private static void emitBoth(MatrixStack.Entry entry, VertexConsumer vc, float x1, float y1, float z1, float x2, float y2, float z2,
                                 float x3, float y3, float z3, float x4, float y4, float z4) {
        emit(entry, vc, x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4);
        emit(entry, vc, x4, y4, z4, x3, y3, z3, x2, y2, z2, x1, y1, z1);
    }

    private static void emit(MatrixStack.Entry entry, VertexConsumer vc, float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float x4, float y4, float z4) {
        v(entry, vc, x1, y1, z1, 0f, 0f);
        v(entry, vc, x2, y2, z2, 0f, 1f);
        v(entry, vc, x3, y3, z3, 1f, 1f);
        v(entry, vc, x4, y4, z4, 1f, 0f);
    }

    private static void v(MatrixStack.Entry entry, VertexConsumer vc, float x, float y, float z, float u, float v) {
        vc.vertex(entry, x, y, z).color(255, 255, 255, 255).texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(entry, 0f, 0f, 1f);
    }
}
