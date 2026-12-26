package com.realvisuals.net;

import com.realvisuals.core.ProxyManager;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.util.ReferenceCountUtil;

import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Queue;

/**
 * Минимальный Netty-хендлер SOCKS5-прокси для Minecraft (в Netty 4.2 у игры нет
 * io.netty.handler.proxy.*). Ставится первым в пайплайн соединения:
 * перехватывает connect() и вместо сервера подключается к SOCKS5-прокси,
 * делает рукопожатие (при необходимости user/pass RFC 1929), открывает туннель
 * к серверу и только потом выпускает наружу channelActive и буферизованные пакеты.
 */
public final class Socks5ProxyNettyHandler extends ChannelDuplexHandler {
    private static final int STATE_IDLE = 0;
    private static final int STATE_GREETING = 1;
    private static final int STATE_AUTH = 2;
    private static final int STATE_CONNECT = 3;
    private static final int STATE_READY = 4;

    private final InetSocketAddress proxyAddress;
    private final String username;
    private final String password;
    private final boolean hasAuth;

    private ChannelPromise connectPromise;
    private InetSocketAddress targetAddress;
    private int state = STATE_IDLE;
    private ByteBuf cumulation;
    private final Queue<PendingWrite> buffered = new ArrayDeque<>();

    private static final class PendingWrite {
        final Object msg;
        final ChannelPromise promise;

        PendingWrite(Object msg, ChannelPromise promise) {
            this.msg = msg;
            this.promise = promise;
        }
    }

    public Socks5ProxyNettyHandler(ProxyManager.Proxy p) {
        this.proxyAddress = new InetSocketAddress(p.host, p.port);
        this.username = p.user == null ? "" : p.user;
        this.password = p.pass == null ? "" : p.pass;
        this.hasAuth = !this.username.isEmpty();
    }

    @Override
    public void connect(ChannelHandlerContext ctx, SocketAddress remoteAddress, SocketAddress localAddress,
                        ChannelPromise promise) throws Exception {
        if (!(remoteAddress instanceof InetSocketAddress isa)) {
            ctx.connect(remoteAddress, localAddress, promise);
            return;
        }
        if (connectPromise != null) {
            promise.tryFailure(new IllegalStateException("SOCKS5: подключение уже идёт"));
            return;
        }
        this.connectPromise = promise;
        this.targetAddress = isa;
        this.state = STATE_IDLE;
        this.cumulation = ctx.alloc().buffer();

        ChannelPromise proxyPromise = ctx.channel().newPromise();
        proxyPromise.addListener(f -> {
            if (!f.isSuccess()) {
                failConnect(ctx, f.cause() != null ? f.cause() : new ConnectException("не удалось подключиться к прокси " + proxyAddress));
            }
        });
        ctx.connect(proxyAddress, localAddress, proxyPromise);
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        if (state != STATE_IDLE) {
            // channelActive от нашего собственного подключения к прокси — начинаем рукопожатие
            return;
        }
        state = STATE_GREETING;
        byte[] greeting = hasAuth ? new byte[]{5, 2, 0, 2} : new byte[]{5, 1, 0};
        ctx.writeAndFlush(Unpooled.wrappedBuffer(greeting));
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (state == STATE_READY) {
            ctx.fireChannelRead(msg);
            return;
        }
        if (!(msg instanceof ByteBuf in)) {
            ctx.fireChannelRead(msg);
            return;
        }
        try {
            if (cumulation == null) cumulation = ctx.alloc().buffer();
            cumulation.writeBytes(in);
        } finally {
            ReferenceCountUtil.release(in);
        }
        try {
            processHandshake(ctx);
        } catch (Throwable t) {
            failConnect(ctx, t instanceof Exception e ? e : new ConnectException("SOCKS5: " + t));
        }
    }

    private void processHandshake(ChannelHandlerContext ctx) throws Exception {
        boolean progress = true;
        while (progress) {
            progress = false;
            if (state == STATE_GREETING) {
                if (cumulation.readableBytes() < 2) return;
                int ver = cumulation.readUnsignedByte();
                int method = cumulation.readUnsignedByte();
                if (ver != 5) throw new ConnectException("SOCKS5: прокси ответил неверной версией " + ver);
                if (method == 0x02) {
                    if (!hasAuth) throw new ConnectException("SOCKS5: прокси требует логин/пароль");
                    byte[] u = username.getBytes(StandardCharsets.UTF_8);
                    byte[] pw = password.getBytes(StandardCharsets.UTF_8);
                    if (u.length > 255 || pw.length > 255) throw new ConnectException("SOCKS5: слишком длинный логин/пароль");
                    ByteBuf auth = ctx.alloc().buffer(3 + u.length + pw.length);
                    auth.writeByte(1);
                    auth.writeByte(u.length);
                    auth.writeBytes(u);
                    auth.writeByte(pw.length);
                    auth.writeBytes(pw);
                    ctx.writeAndFlush(auth);
                    state = STATE_AUTH;
                    progress = true;
                } else if (method == 0x00) {
                    sendConnect(ctx);
                    progress = true;
                } else {
                    throw new ConnectException("SOCKS5: неподдерживаемый способ авторизации " + method);
                }
            } else if (state == STATE_AUTH) {
                if (cumulation.readableBytes() < 2) return;
                cumulation.readUnsignedByte();
                int status = cumulation.readUnsignedByte();
                if (status != 0) throw new ConnectException("SOCKS5: прокси отклонил логин/пароль (код " + status + ")");
                sendConnect(ctx);
                progress = true;
            } else if (state == STATE_CONNECT) {
                if (cumulation.readableBytes() < 4) return;
                int ver = cumulation.readUnsignedByte();
                int rep = cumulation.readUnsignedByte();
                cumulation.readUnsignedByte();
                int atyp = cumulation.readUnsignedByte();
                if (ver != 5) throw new ConnectException("SOCKS5: неверный ответ прокси");
                if (rep != 0) throw new ConnectException("SOCKS5: прокси отклонил подключение к серверу (код " + rep + ")");
                int need;
                if (atyp == 1) need = 4 + 2;
                else if (atyp == 4) need = 16 + 2;
                else if (atyp == 3) {
                    if (cumulation.readableBytes() < 1) {
                        cumulation.readerIndex(cumulation.readerIndex() - 4);
                        return;
                    }
                    int len = cumulation.getUnsignedByte(cumulation.readerIndex());
                    need = 1 + len + 2;
                } else {
                    throw new ConnectException("SOCKS5: неизвестный тип адреса в ответе " + atyp);
                }
                if (cumulation.readableBytes() < need) {
                    // не хватает данных: вернём индекс на начало ответа (4 прочитанных байта)
                    cumulation.readerIndex(cumulation.readerIndex() - 4);
                    return;
                }
                cumulation.skipBytes(need);
                state = STATE_READY;
                onReady(ctx);
                return;
            }
        }
    }

    private void sendConnect(ChannelHandlerContext ctx) throws ConnectException {
        String host = targetAddress.getHostString();
        if (host == null) host = targetAddress.getAddress() != null ? targetAddress.getAddress().getHostAddress() : "";
        byte[] hb = host.getBytes(StandardCharsets.US_ASCII);
        if (hb.length == 0 || hb.length > 255) throw new ConnectException("SOCKS5: недопустимый адрес сервера");
        int port = targetAddress.getPort();
        ByteBuf req = ctx.alloc().buffer(5 + hb.length + 2);
        req.writeByte(5);
        req.writeByte(1);
        req.writeByte(0);
        req.writeByte(3);
        req.writeByte(hb.length);
        req.writeBytes(hb);
        req.writeByte((port >> 8) & 0xFF);
        req.writeByte(port & 0xFF);
        ctx.writeAndFlush(req);
        state = STATE_CONNECT;
    }

    private void onReady(ChannelHandlerContext ctx) {
        state = STATE_READY;
        ctx.fireChannelActive();
        while (!buffered.isEmpty()) {
            PendingWrite pw = buffered.poll();
            ctx.write(pw.msg, pw.promise);
        }
        ctx.flush();
        if (connectPromise != null) {
            connectPromise.trySuccess();
        }
        if (cumulation != null) {
            if (cumulation.readableBytes() > 0) {
                ctx.fireChannelRead(cumulation);
                cumulation = null;
            } else {
                cumulation.release();
                cumulation = null;
            }
        }
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        if (state == STATE_READY) {
            ctx.write(msg, promise);
        } else {
            buffered.add(new PendingWrite(msg, promise));
        }
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        if (connectPromise != null && !connectPromise.isDone()) {
            failConnect(ctx, new ConnectException("SOCKS5: соединение с прокси закрыто"));
        }
        super.channelInactive(ctx);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        if (connectPromise != null && !connectPromise.isDone()) {
            failConnect(ctx, cause);
        } else {
            ctx.fireExceptionCaught(cause);
        }
    }

    private void failConnect(ChannelHandlerContext ctx, Throwable cause) {
        if (connectPromise != null && !connectPromise.isDone()) {
            connectPromise.tryFailure(cause);
        }
        releaseBuffered();
        if (cumulation != null) {
            cumulation.release();
            cumulation = null;
        }
        state = STATE_IDLE;
        ctx.close();
    }

    private void releaseBuffered() {
        PendingWrite pw;
        while ((pw = buffered.poll()) != null) {
            ReferenceCountUtil.release(pw.msg);
            pw.promise.tryFailure(new ConnectException("SOCKS5: подключение отменено"));
        }
    }
}
