package com.realvisuals.core;

import com.realvisuals.gui.ResourcePackBypassScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientCommonNetworkHandler;
import net.minecraft.network.packet.c2s.common.ResourcePackStatusC2SPacket;
import net.minecraft.network.packet.s2c.common.ResourcePackSendS2CPacket;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Обход обязательных ресурспаков сервера.
 * Когда функция включена (AdminConfig.blockRequiredPacks), входящий ResourcePackSendS2CPacket
 * не обрабатывается ванилью сразу: показывается экран с кнопкой «Не применять».
 * При нажатии клиент отвечает серверу ACCEPTED + SUCCESSFULLY_LOADED, не применяя пак — кика нет.
 */
public final class ResourcePackHelper {
    private static final AtomicBoolean REPLAY = new AtomicBoolean(false);

    private ResourcePackHelper() {
    }

    /** Вызывается из миксина на HEAD onResourcePackSend. true — отменить ванильную обработку. */
    public static boolean intercept(ResourcePackSendS2CPacket packet, ClientCommonNetworkHandler handler) {
        if (REPLAY.getAndSet(false)) return false;
        if (!AdminConfig.blockRequiredPacks) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return false;
        ResourcePackBypassScreen screen = new ResourcePackBypassScreen(packet, () -> {
            REPLAY.set(true);
            try {
                handler.onResourcePackSend(packet);
            } finally {
                REPLAY.set(false);
            }
        });
        mc.execute(() -> mc.setScreen(screen));
        return true;
    }

    /** Пропустить пак: серверу отправляется финальный статус «загружен», пак не применяется. */
    public static void skip(ResourcePackSendS2CPacket packet) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) return;
        try {
            mc.player.networkHandler.sendPacket(new ResourcePackStatusC2SPacket(
                    packet.id(), ResourcePackStatusC2SPacket.Status.ACCEPTED));
            mc.player.networkHandler.sendPacket(new ResourcePackStatusC2SPacket(
                    packet.id(), ResourcePackStatusC2SPacket.Status.SUCCESSFULLY_LOADED));
            ClientCommands.msg("Ресурспак сервера пропущен: не применён, но сервер считает его загруженным.");
        } catch (Throwable t) {
            ClientCommands.msg("Ошибка пропуска ресурспака: " + t);
        }
    }
}
