package com.realvisuals.core;

import net.minecraft.client.MinecraftClient;

import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Внутренняя запись экрана: снимает экран 10 кадров/с в recordings/rec-…/frame_*.jpg,
 * при остановке — пытается собрать video.mp4 через ffmpeg (если ffmpeg есть в PATH/папке игры).
 */
public final class ScreenRecorder {
    private static volatile boolean recording = false;
    private static volatile Thread worker;
    private static volatile Path dir;
    private static volatile int frames = 0;
    private static volatile String status = "не пишет";

    private ScreenRecorder() {
    }

    public static boolean isRecording() {
        return recording;
    }

    public static String status() {
        return status;
    }

    public static void toggle() {
        if (recording) stop();
        else start();
    }

    public static void start() {
        if (recording) return;
        try {
            Path base = MinecraftClient.getInstance().runDirectory.toPath().resolve("recordings");
            dir = base.resolve("rec-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()));
            Files.createDirectories(dir);
        } catch (Exception e) {
            status = "Ошибка папки: " + e;
            return;
        }
        recording = true;
        frames = 0;
        status = "запись... (кадры в recordings/…)";
        worker = new Thread(() -> {
            try {
                Robot robot = new Robot();
                Rectangle screen = new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
                long frameNs = 1_000_000_000L / 10;
                long next = System.nanoTime();
                while (recording) {
                    BufferedImage img = robot.createScreenCapture(screen);
                    ImageIO.write(img, "jpg", dir.resolve(String.format("frame_%05d.jpg", frames)).toFile());
                    frames++;
                    next += frameNs;
                    long sleep = (next - System.nanoTime()) / 1_000_000L;
                    if (sleep > 0) Thread.sleep(sleep);
                    else next = System.nanoTime();
                }
            } catch (Throwable t) {
                status = "Ошибка записи: " + t;
            } finally {
                recording = false;
                finishEncode();
            }
        }, "MukhosranskRecorder");
        worker.setDaemon(true);
        worker.start();
    }

    public static void stop() {
        if (recording) {
            recording = false;
            status = "останавливаю и сохраняю...";
        }
    }

    private static void finishEncode() {
        String mp4done = null;
        try {
            Path out = dir.resolve("video.mp4");
            Path ff = findFfmpeg();
            if (ff != null && frames > 0) {
                ProcessBuilder pb = new ProcessBuilder(ff.toString(), "-y", "-framerate", "10",
                        "-i", dir.resolve("frame_%05d.jpg").toString(),
                        "-c:v", "libx264", "-pix_fmt", "yuv420p",
                        "-vf", "scale=trunc(iw/2)*2:trunc(ih/2)*2", out.toString());
                pb.redirectErrorStream(true);
                Process p = pb.start();
                p.getInputStream().readAllBytes();
                int code = p.waitFor();
                if (code == 0 && Files.exists(out)) mp4done = out.toString();
            }
        } catch (Throwable ignored) {
        }
        if (mp4done != null) status = "Готово: " + mp4done;
        else status = "Сохранено кадров: " + frames + " в " + dir + " (для mp4 нужен ffmpeg в PATH или ffmpeg.exe в папке игры)";
    }

    private static Path findFfmpeg() {
        try {
            Process p = new ProcessBuilder("ffmpeg", "-version").redirectErrorStream(true).start();
            p.getInputStream().readAllBytes();
            if (p.waitFor() == 0) return Path.of("ffmpeg");
        } catch (Throwable ignored) {
        }
        try {
            Path local = MinecraftClient.getInstance().runDirectory.toPath().resolve("ffmpeg.exe");
            if (Files.exists(local)) return local;
        } catch (Throwable ignored) {
        }
        return null;
    }
}
