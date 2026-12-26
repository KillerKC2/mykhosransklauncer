package com.realvisuals.gui;

import com.realvisuals.core.AdminConfig;
import com.realvisuals.core.ConfigManager;
import com.realvisuals.render.RenderUtil;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerWarningScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

/**
 * Оформление главного меню «Мухосранск клиент» (замена ванильного TitleScreen):
 * тёмный фон с ночным блоковым лесом, верхняя неоновая панель с четырьмя кнопками
 * (Одиночная игра, Сетевая игра, Настройки..., Выйти из игры), центральная рамка
 * с логотипом и жёлтый сплэш под ней.
 */
public final class TitleScreenStyle {
    private TitleScreenStyle() {
    }

    public static final Identifier LOGO_ID = Identifier.of("realvisuals", "textures/gui/logo.png");
    public static final Identifier BG_ID = Identifier.of("realvisuals", "textures/gui/title_bg.png");
    public static final int LOGO_TEX = 512;
    private static final int BG_TEX_W = 1280;
    private static final int BG_TEX_H = 723;

    private static final int PANEL_X = 10;
    private static final int PANEL_Y = 8;
    private static final int PANEL_H = 46;
    private static final int BTN_PAD = 8;
    private static final int BTN_GAP = 8;
    private static final int BTN_H = 34;
    private static final int ICON = 16;
    private static final int ICON_GAP = 6;

    private static final int CYAN = 0xFF22E6FF;
    private static final int CYAN_HI = 0xFF9AF6FF;
    private static final int PURPLE = 0xFFB45CFF;
    private static final int PURPLE_HI = 0xFFDCB2FF;
    private static final int MAGENTA = 0xFFFF5AD2;
    private static final int MAGENTA_HI = 0xFFFFA8E8;

    private static final String SPLASH = "Loved by millions!";

    private static final String[] ICON_HOME = {
            ".......##.......",
            "......####......",
            ".....######.....",
            "....########....",
            "...##########...",
            "..############..",
            ".##############.",
            "################",
            "..############..",
            "..#..........#..",
            "..#.##....##.#..",
            "..#.##....##.#..",
            "..#..........#..",
            "..#..........#..",
            "..############..",
            "................"
    };
    private static final String[] ICON_GLOBE = {
            ".....######.....",
            "...##..##..##...",
            "..#...#..#...#..",
            "..#...#..#...#..",
            ".#....#..#....#.",
            ".#....#..#....#.",
            "#.....#..#.....#",
            "#.....#..#.....#",
            "#.....#..#.....#",
            "#.....#..#.....#",
            ".#....#..#....#.",
            ".#....#..#....#.",
            "..#...#..#...#..",
            "..#...#..#...#..",
            "...##..##..##...",
            ".....######....."
    };
    private static final String[] ICON_GEAR = {
            "......####......",
            "......####......",
            "..##..####..##..",
            "..##..####..##..",
            "..############..",
            "..############..",
            "#####..##..#####",
            "#####......#####",
            "#####......#####",
            "#####..##..#####",
            "..############..",
            "..############..",
            "..##..####..##..",
            "..##..####..##..",
            "......####......",
            "......####......"
    };
    private static final String[] ICON_POWER = {
            "......####......",
            "......####......",
            "....##.##.##....",
            "...##..##..##...",
            "..#....##....#..",
            "..#....##....#..",
            ".##....##....##.",
            ".#.....##.....#.",
            ".#............#.",
            ".#............#.",
            ".#............#.",
            "..#..........#..",
            "..#..........#..",
            "...##......##...",
            "....###..###....",
            "......####......"
    };

    private record Btn(String id, String label, String[] icon, int x, int y, int w, int h, int accent, int accentHi) {
        boolean contains(int mx, int my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private static List<Btn> buttons(int width) {
        int pw = Math.max(120, width - PANEL_X * 2);
        int bw = (pw - BTN_PAD * 2 - BTN_GAP * 3) / 4;
        int by = PANEL_Y + (PANEL_H - BTN_H) / 2;
        int bx = PANEL_X + BTN_PAD;
        List<Btn> list = new ArrayList<>(4);
        list.add(new Btn("singleplayer", "Одиночная игра", ICON_HOME, bx, by, bw, BTN_H, CYAN, CYAN_HI));
        bx += bw + BTN_GAP;
        list.add(new Btn("multiplayer", "Сетевая игра", ICON_GLOBE, bx, by, bw, BTN_H, PURPLE, PURPLE_HI));
        bx += bw + BTN_GAP;
        list.add(new Btn("options", "Настройки...", ICON_GEAR, bx, by, bw, BTN_H, PURPLE, PURPLE_HI));
        bx += bw + BTN_GAP;
        list.add(new Btn("quit", "Выйти из игры", ICON_POWER, bx, by, bw, BTN_H, MAGENTA, MAGENTA_HI));
        return list;
    }

    public static void render(Screen screen, DrawContext ctx, int mouseX, int mouseY) {
        int w = screen.width;
        int h = screen.height;
        TextRenderer tr = screen.getTextRenderer();

        // 1. Фон: ночной блоковый лес (масштаб cover) + затемнение для читаемости меню
        float scale = Math.max((float) w / BG_TEX_W, (float) h / BG_TEX_H);
        int dw = (int) Math.ceil(BG_TEX_W * scale);
        int dh = (int) Math.ceil(BG_TEX_H * scale);
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, BG_ID, (w - dw) / 2, (h - dh) / 2,
                0f, 0f, dw, dh, BG_TEX_W, BG_TEX_H, BG_TEX_W, BG_TEX_H, 0xFFFFFFFF);
        ctx.fillGradient(0, 0, w, h, 0x30000000, 0xB806060C);

        // 2. Верхняя неоновая панель с четырьмя кнопками
        int pw = Math.max(120, w - PANEL_X * 2);
        RenderUtil.roundedRect(ctx, PANEL_X - 2, PANEL_Y - 2, pw + 4, PANEL_H + 4, 13, 0x142CE8FF);
        RenderUtil.roundedRect(ctx, PANEL_X, PANEL_Y, pw, PANEL_H, 11, 0xE60B0B15);
        ctx.fill(PANEL_X + 14, PANEL_Y + PANEL_H - 1, PANEL_X + pw - 14, PANEL_Y + PANEL_H, 0x552CE8FF);
        for (Btn b : buttons(w)) {
            drawButton(ctx, tr, b, b.contains(mouseX, mouseY));
        }

        // 3. Нижняя панель: меню клиента, обратная связь Telegram, переключатель кастомного меню
        drawMenuButton(ctx, tr, screen, mouseX, mouseY);
        drawBottomButton(ctx, tr, BOTTOM_TG_X, screen.height - BOTTOM_BTN_H - 10, BOTTOM_TG_W, BOTTOM_BTN_H,
                "✈ Telegram", "t.me/KillerKC2", 0xFF2AABEE, 0xFF8FD6FF,
                bottomHover(BOTTOM_TG_X, screen.height - BOTTOM_BTN_H - 10, BOTTOM_TG_W, BOTTOM_BTN_H, mouseX, mouseY));
        drawBottomButton(ctx, tr, BOTTOM_CFG_X, screen.height - BOTTOM_BTN_H - 10, BOTTOM_CFG_W, BOTTOM_BTN_H,
                "Скрыть кастомное меню", "вернуть — в меню клиента → Настройки", 0xFFB45CFF, 0xFFDCB2FF,
                bottomHover(BOTTOM_CFG_X, screen.height - BOTTOM_BTN_H - 10, BOTTOM_CFG_W, BOTTOM_BTN_H, mouseX, mouseY));
    }

    private static final int MENU_BTN = 22;
    private static final int BOTTOM_BTN_H = 22;
    private static final int BOTTOM_TG_X = 38;
    private static final int BOTTOM_TG_W = 112;
    private static final int BOTTOM_CFG_X = 156;
    private static final int BOTTOM_CFG_W = 178;
    private static final String TG_URL = "https://t.me/KillerKC2";

    private static boolean menuBtnHover(int w, int h, int mx, int my) {
        return bottomHover(10, h - MENU_BTN - 10, MENU_BTN, MENU_BTN, mx, my);
    }

    private static boolean bottomHover(int bx, int by, int bw, int bh, int mx, int my) {
        return mx >= bx && mx < bx + bw && my >= by && my < by + bh;
    }

    private static boolean tgHover(int w, int h, int mx, int my) {
        return bottomHover(BOTTOM_TG_X, h - BOTTOM_BTN_H - 10, BOTTOM_TG_W, BOTTOM_BTN_H, mx, my);
    }

    private static boolean cfgHover(int w, int h, int mx, int my) {
        return bottomHover(BOTTOM_CFG_X, h - BOTTOM_BTN_H - 10, BOTTOM_CFG_W, BOTTOM_BTN_H, mx, my);
    }

    private static void drawBottomButton(DrawContext ctx, TextRenderer tr, int bx, int by, int bw, int bh,
                                         String title, String sub, int base, int hi, boolean hover) {
        int accent = hover ? hi : base;
        RenderUtil.roundedRect(ctx, bx - 1, by - 1, bw + 2, bh + 2, 8, RenderUtil.withAlpha(accent, hover ? 0.55f : 0.28f));
        RenderUtil.roundedRect(ctx, bx, by, bw, bh, 7, accent);
        RenderUtil.roundedRect(ctx, bx + 1, by + 1, bw - 2, bh - 2, 6, hover ? 0xFF1F1F33 : 0xFF10101A);
        int tw = tr.getWidth(title), sw = tr.getWidth(sub);
        float sc = Math.min(1f, (bw - 12f) / Math.max(1, Math.max(tw, sw)));
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(bx + bw / 2f, by + bh / 2f);
        m.scale(sc, sc);
        ctx.drawText(tr, title, -tw / 2, -8, accent, false);
        ctx.drawText(tr, sub, -sw / 2, 1, 0xFFB8B8C4, false);
        m.popMatrix();
    }

    private static void drawMenuButton(DrawContext ctx, TextRenderer tr, Screen screen, int mouseX, int mouseY) {
        int bx = 10;
        int by = screen.height - MENU_BTN - 10;
        boolean hover = menuBtnHover(screen.width, screen.height, mouseX, mouseY);
        int accent = hover ? CYAN_HI : CYAN;
        RenderUtil.roundedRect(ctx, bx - 2, by - 2, MENU_BTN + 4, MENU_BTN + 4, 9,
                RenderUtil.withAlpha(accent, hover ? 0.35f : 0.18f));
        RenderUtil.roundedRect(ctx, bx, by, MENU_BTN, MENU_BTN, 7, accent);
        RenderUtil.roundedRect(ctx, bx + 1, by + 1, MENU_BTN - 2, MENU_BTN - 2, 6, hover ? 0xFF1F1F33 : 0xFF10101A);
        String s = "M";
        ctx.drawText(tr, s, bx + MENU_BTN / 2 - tr.getWidth(s) / 2, by + (MENU_BTN - 8) / 2, accent, false);
    }

    private static void drawButton(DrawContext ctx, TextRenderer tr, Btn b, boolean hover) {
        int accent = hover ? b.accentHi() : b.accent();
        // неоновое свечение вокруг кнопки
        RenderUtil.roundedRect(ctx, b.x() - 3, b.y() - 3, b.w() + 6, b.h() + 6, 11,
                RenderUtil.withAlpha(accent, hover ? 0.34f : 0.18f));
        RenderUtil.roundedRect(ctx, b.x() - 1, b.y() - 1, b.w() + 2, b.h() + 2, 9,
                RenderUtil.withAlpha(accent, hover ? 0.50f : 0.30f));
        // корпус: неоновая рамка 1px + тёмная заливка
        RenderUtil.roundedRect(ctx, b.x(), b.y(), b.w(), b.h(), 8, accent);
        RenderUtil.roundedRect(ctx, b.x() + 1, b.y() + 1, b.w() - 2, b.h() - 2, 7,
                hover ? 0xFF1F1F33 : 0xFF10101A);

        int textW = tr.getWidth(b.label());
        int total = ICON + ICON_GAP + textW;
        // если кнопка узкая — немного уменьшаем содержимое (иконка + подпись), чтобы подпись всегда была видна
        float sc = Math.min(1f, (b.w() - 10f) / Math.max(1, total));
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(b.x() + b.w() / 2f, b.y() + b.h() / 2f);
        m.scale(sc, sc);
        int startX = -total / 2;
        drawIcon(ctx, b.icon(), startX, -ICON / 2, accent);
        ctx.drawText(tr, b.label(), startX + ICON + ICON_GAP, -4,
                hover ? 0xFFFFFFFF : 0xFFE8E8F5, true);
        m.popMatrix();
    }

    private static void drawIcon(DrawContext ctx, String[] art, int x, int y, int color) {
        for (int row = 0; row < art.length; row++) {
            String line = art[row];
            int col = 0;
            while (col < line.length()) {
                if (line.charAt(col) != '#') {
                    col++;
                    continue;
                }
                int start = col;
                while (col < line.length() && line.charAt(col) == '#') {
                    col++;
                }
                ctx.fill(x + start, y + row, x + col, y + row + 1, color);
            }
        }
    }

    public static boolean mouseClicked(Screen screen, Click click) {
        if (click.button() != 0) {
            return false;
        }
        int mx = (int) Math.floor(click.x());
        int my = (int) Math.floor(click.y());
        if (menuBtnHover(screen.width, screen.height, mx, my)) {
            MinecraftClient mc = MinecraftClient.getInstance();
            ClickableWidget.playClickSound(mc.getSoundManager());
            mc.setScreen(new ClickGuiScreen());
            return true;
        }
        if (tgHover(screen.width, screen.height, mx, my)) {
            MinecraftClient mc = MinecraftClient.getInstance();
            ClickableWidget.playClickSound(mc.getSoundManager());
            openTg();
            return true;
        }
        if (cfgHover(screen.width, screen.height, mx, my)) {
            MinecraftClient mc = MinecraftClient.getInstance();
            ClickableWidget.playClickSound(mc.getSoundManager());
            AdminConfig.customMainMenu = false;
            ConfigManager.save();
            mc.setScreen(new net.minecraft.client.gui.screen.TitleScreen());
            return true;
        }
        for (Btn b : buttons(screen.width)) {
            if (b.contains(mx, my)) {
                perform(screen, b.id());
                return true;
            }
        }
        return false;
    }

    private static void openTg() {
        try {
            Util.getOperatingSystem().open(new java.net.URI(TG_URL));
        } catch (Throwable ignored) {
        }
    }

    private static void perform(Screen screen, String id) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClickableWidget.playClickSound(mc.getSoundManager());
        switch (id) {
            case "singleplayer" -> mc.setScreen(new SelectWorldScreen(screen));
            case "multiplayer" -> {
                if (mc.options.skipMultiplayerWarning) {
                    mc.setScreen(new MultiplayerScreen(screen));
                } else {
                    mc.setScreen(new MultiplayerWarningScreen(screen));
                }
            }
            case "options" -> mc.setScreen(new OptionsScreen(screen, mc.options));
            case "quit" -> mc.scheduleStop();
            default -> {
            }
        }
    }
}
