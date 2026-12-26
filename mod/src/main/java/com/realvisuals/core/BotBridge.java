package com.realvisuals.core;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Локальный TCP-мост для Python-ботов (только 127.0.0.1:48721, работает в админ-режиме).
 * Протокол: одна строка-команда на соединение/сток, в ответ одна строка ("OK ..." / "ERR ...").
 * Команды: ping, chat &lt;текст&gt;, command &lt;команда&gt;, attack|use|forward|back|left|right|jump|sneak|sprint [down|up],
 * look &lt;yaw&gt; &lt;pitch&gt;, slot &lt;1..9&gt;, drop [all], pos, stop.
 */
public final class BotBridge {
    public static final int PORT = 48721;

    private static volatile ServerSocket server;
    private static volatile boolean running;

    private BotBridge() {
    }

    public static synchronized void start() {
        if (running) return;
        running = true;
        Thread t = new Thread(BotBridge::acceptLoop, "MukhosranskBotBridge");
        t.setDaemon(true);
        t.start();
    }

    public static synchronized void stop() {
        running = false;
        try {
            if (server != null) server.close();
        } catch (Exception ignored) {
        }
        server = null;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null) {
            mc.execute(() -> {
                try {
                    releaseAll(mc);
                } catch (Throwable ignored) {
                }
            });
        }
    }

    public static boolean running() {
        return running;
    }

    private static void acceptLoop() {
        try {
            ServerSocket s = new ServerSocket(PORT, 8, InetAddress.getByName("127.0.0.1"));
            server = s;
            while (running) {
                try (Socket c = s.accept()) {
                    handleClient(c);
                } catch (Exception ignored) {
                    if (!running) break;
                }
            }
        } catch (Exception e) {
            running = false;
        }
    }

    private static void handleClient(Socket c) throws Exception {
        c.setTcpNoDelay(true);
        BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
        PrintWriter out = new PrintWriter(new OutputStreamWriter(c.getOutputStream(), StandardCharsets.UTF_8), true);
        String line;
        while ((line = in.readLine()) != null) {
            if (!running) break;
            out.println(execute(line));
        }
    }

    private static String execute(String line) {
        String t = line.trim();
        if (t.isEmpty()) return "ERR empty";
        String[] p = t.split("\\s+", 2);
        String cmd = p[0].toLowerCase(Locale.ROOT);
        String arg = p.length > 1 ? p[1] : "";
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return "ERR no client";
        CompletableFuture<String> fut = new CompletableFuture<>();
        mc.execute(() -> {
            try {
                fut.complete(runOnGameThread(mc, cmd, arg));
            } catch (Throwable ex) {
                fut.complete("ERR " + ex);
            }
        });
        try {
            return fut.get(3, TimeUnit.SECONDS);
        } catch (Exception e) {
            return "ERR timeout";
        }
    }

    private static String runOnGameThread(MinecraftClient mc, String cmd, String arg) {
        if (cmd.equals("ping")) return "PONG";
        if (mc.player == null || mc.options == null) return "ERR not in world";
        switch (cmd) {
            case "chat" -> {
                if (arg.isEmpty()) return "ERR usage: chat <text>";
                mc.player.networkHandler.sendChatMessage(arg);
                return "OK";
            }
            case "command" -> {
                if (arg.isEmpty()) return "ERR usage: command <cmd>";
                mc.player.networkHandler.sendChatCommand(arg.startsWith("/") ? arg.substring(1) : arg);
                return "OK";
            }
            case "attack" -> {
                return key(mc.options.attackKey, arg);
            }
            case "use" -> {
                return key(mc.options.useKey, arg);
            }
            case "forward" -> {
                return key(mc.options.forwardKey, arg);
            }
            case "back" -> {
                return key(mc.options.backKey, arg);
            }
            case "left" -> {
                return key(mc.options.leftKey, arg);
            }
            case "right" -> {
                return key(mc.options.rightKey, arg);
            }
            case "jump" -> {
                return key(mc.options.jumpKey, arg);
            }
            case "sneak" -> {
                return key(mc.options.sneakKey, arg);
            }
            case "sprint" -> {
                return key(mc.options.sprintKey, arg);
            }
            case "look" -> {
                String[] v = arg.trim().split("\\s+");
                if (v.length < 2) return "ERR usage: look <yaw> <pitch>";
                mc.player.setYaw(Float.parseFloat(v[0]));
                mc.player.setPitch(Float.parseFloat(v[1]));
                return "OK";
            }
            case "slot" -> {
                int n = Integer.parseInt(arg.trim());
                if (n < 1 || n > 9) return "ERR slot 1..9";
                mc.player.getInventory().setSelectedSlot(n - 1);
                return "OK";
            }
            case "drop" -> {
                mc.player.dropSelectedItem(arg.trim().equalsIgnoreCase("all"));
                return "OK";
            }
            case "pos" -> {
                return String.format(Locale.ROOT, "POS %.2f %.2f %.2f YAW %.1f PITCH %.1f",
                        mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYaw(), mc.player.getPitch());
            }
            case "stop" -> {
                releaseAll(mc);
                return "OK";
            }
            default -> {
                return "ERR unknown: " + cmd;
            }
        }
    }

    private static String key(KeyBinding kb, String arg) {
        String a = arg.trim().toLowerCase(Locale.ROOT);
        if (a.isEmpty() || a.equals("down") || a.equals("on") || a.equals("true") || a.equals("1")) {
            kb.setPressed(true);
        } else {
            kb.setPressed(false);
        }
        return "OK";
    }

    private static void releaseAll(MinecraftClient mc) {
        if (mc == null || mc.options == null) return;
        mc.options.attackKey.setPressed(false);
        mc.options.useKey.setPressed(false);
        mc.options.forwardKey.setPressed(false);
        mc.options.backKey.setPressed(false);
        mc.options.leftKey.setPressed(false);
        mc.options.rightKey.setPressed(false);
        mc.options.jumpKey.setPressed(false);
        mc.options.sneakKey.setPressed(false);
        mc.options.sprintKey.setPressed(false);
    }
}
