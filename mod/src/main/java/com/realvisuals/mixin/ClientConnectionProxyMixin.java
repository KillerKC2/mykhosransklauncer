package com.realvisuals.mixin;

import com.realvisuals.core.ProxyManager;
import com.realvisuals.net.Socks5ProxyNettyHandler;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelPipeline;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.NetworkingBackend;
import net.minecraft.network.handler.PacketSizeLogger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.InetSocketAddress;

/**
 * «Обход IP» прямо в игре: при включённом режиме в Netty-пайплайн нового подключения к серверу
 * добавляется собственный SOCKS5-хендлер — весь игровой трафик Minecraft идёт через выбранный прокси.
 * Для локальных (singleplayer/LAN на localhost) подключений прокси не применяется.
 * Цели в intermediary-именах (remap = false): class_2535 = ClientConnection,
 * method_52271(InetSocketAddress, NetworkingBackend, ClientConnection) = connect (ChannelFuture),
 * method_48311(ChannelPipeline, NetworkSide, boolean, PacketSizeLogger) = addHandlers.
 */
@Mixin(targets = "net/minecraft/class_2535", remap = false)
public abstract class ClientConnectionProxyMixin {
    @Inject(method = "method_52271(Ljava/net/InetSocketAddress;Lnet/minecraft/class_12239;Lnet/minecraft/class_2535;)Lio/netty/channel/ChannelFuture;",
            at = @At("HEAD"), remap = false)
    private static void mukhosransk$noteConnectTarget(InetSocketAddress address, NetworkingBackend backend, ClientConnection connection,
                                                      CallbackInfoReturnable<ChannelFuture> cir) {
        ProxyManager.noteConnectTarget(address);
    }

    @Inject(method = "method_48311(Lio/netty/channel/ChannelPipeline;Lnet/minecraft/class_2598;ZLnet/minecraft/class_8762;)V",
            at = @At("HEAD"), remap = false)
    private static void mukhosransk$addProxyHandler(ChannelPipeline pipeline, NetworkSide side, boolean local, PacketSizeLogger logger,
                                                    CallbackInfo ci) {
        ProxyManager.Proxy p = ProxyManager.consumeProxyForConnect();
        if (p == null) return;
        pipeline.addFirst("mukhosransk_socks", new Socks5ProxyNettyHandler(p));
    }
}
