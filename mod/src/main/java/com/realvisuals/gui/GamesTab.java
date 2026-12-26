package com.realvisuals.gui;

import com.realvisuals.core.AdminConfig;
import com.realvisuals.core.ConfigManager;
import com.realvisuals.core.Lang;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** Мини-игры: кликер и казино-рулетка. */
public final class GamesTab {
    private static long lastClickAt = 0;
    private static int betIdx = 0;
    private static final int[] BETS = {10, 50, 100, 250};
    private static boolean spinning = false;
    private static long spinEnd = 0;
    private static int spinChoice = 0;
    private static int spinBet = 0;
    private static int lastResult = -1;
    private static String lastResultText = "";

    private GamesTab() {
    }

    private static boolean isRed(int n) {
        switch (n) {
            case 1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36:
                return true;
            default:
                return false;
        }
    }

    public static void render(ClickGuiScreen host, DrawContext ctx, TextRenderer tr, int x, int y0, int w, int h, int mouseX, int mouseY, int scroll) {
        ctx.enableScissor(x, y0, x + w, y0 + h);
        int vt = y0, vb = y0 + h;
        int y = y0 - scroll;
        int startY = y;
        int left = x + 2, rw = w - 6;
        long now = System.currentTimeMillis();

        // ---- Кликер ----
        y = DeveloperTab.header(ctx, tr, left, y, Lang.t("Кликер"));
        ctx.drawText(tr, "Счёт: " + AdminConfig.clickerScore + "   Лучший: " + AdminConfig.clickerBest, left + 4, y, Theme.TEXT, false);
        y += 14;
        if (y + 44 > vt && y < vb) {
            int bw = 180, bh = 40, bx = left + (rw - bw) / 2;
            float pulse = Math.max(0f, 1f - (now - lastClickAt) / 180f);
            boolean hov = mouseX >= bx && mouseX <= bx + bw && mouseY >= y && mouseY <= y + bh;
            int base = RenderUtil.lerpColor(Theme.BG_ELEMENT, Theme.ACCENT, hov ? 1f : 0.45f);
            int bg = RenderUtil.lerpColor(base, 0xFFFFFFFF, pulse * 0.35f);
            RenderUtil.roundedRect(ctx, bx, y, bw, bh, 12, bg);
            String lbl = Lang.t("КЛИК!");
            ctx.drawText(tr, lbl, bx + (bw - tr.getWidth(lbl)) / 2, y + 16, hov ? Theme.ON_DARK : Theme.TEXT, true);
            if (y >= vt && y + bh <= vb) {
                host.zone(bx, y, bw, bh, () -> {
                    AdminConfig.clickerScore++;
                    if (AdminConfig.clickerScore > AdminConfig.clickerBest) AdminConfig.clickerBest = AdminConfig.clickerScore;
                    lastClickAt = System.currentTimeMillis();
                });
            }
            if (pulse > 0.05f) {
                ctx.drawText(tr, "+1", bx + bw + 8, y + (int) (14 - pulse * 14), RenderUtil.withAlpha(Theme.ACCENT, pulse), false);
            }
        }
        y += 52;
        y = DeveloperTab.hint(ctx, tr, left, y, "Счёт и рекорд сохраняются в конфиге при закрытии меню.", rw, vt, vb);
        y += 10;

        // ---- Рулетка ----
        y = DeveloperTab.header(ctx, tr, left, y, Lang.t("Рулетка"));
        ctx.drawText(tr, "Баланс: " + AdminConfig.casinoCoins + " монет", left + 4, y, Theme.TEXT, false);
        y += 14;
        int circle = 64;
        if (y + circle > vt && y < vb) {
            int cx = left + rw / 2;
            int num;
            int col;
            if (spinning) {
                num = (int) ((now / 60) % 37);
                col = num == 0 ? 0xFF1F9D55 : (isRed(num) ? 0xFFC22D3A : 0xFF20222E);
                if (now >= spinEnd) {
                    spinning = false;
                    lastResult = (int) (Math.random() * 37);
                    boolean win;
                    if (spinChoice == 2) win = lastResult == 0;
                    else if (spinChoice == 0) win = lastResult != 0 && isRed(lastResult);
                    else win = lastResult != 0 && !isRed(lastResult);
                    if (win) {
                        int mult = spinChoice == 2 ? 14 : 2;
                        AdminConfig.casinoCoins += spinBet * mult;
                        lastResultText = "Выпало " + lastResult + " — ВЫИГРЫШ +" + (spinBet * mult);
                    } else {
                        lastResultText = "Выпало " + lastResult + " — проигрыш " + spinBet;
                    }
                    ConfigManager.save();
                }
            } else if (lastResult >= 0) {
                num = lastResult;
                col = num == 0 ? 0xFF1F9D55 : (isRed(num) ? 0xFFC22D3A : 0xFF20222E);
            } else {
                num = lastResult;
                col = Theme.BG_CARD;
            }
            int rx = cx - circle / 2;
            RenderUtil.roundedRect(ctx, rx, y, circle, circle, 32, col);
            String ns = num >= 0 ? String.valueOf(num) : "?";
            ctx.drawText(tr, ns, cx - tr.getWidth(ns) / 2, y + 28, 0xFFFFFFFF, true);
        }
        y += circle + 6;
        y = DeveloperTab.hint(ctx, tr, left, y, lastResultText.isEmpty() ? "Ставка: выбери цвет — колесо 0..36 крутится 1.6 сек." : lastResultText, rw, vt, vb);
        int bet = BETS[betIdx % BETS.length];
        y = DeveloperTab.buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{"Ставка: " + bet, Lang.t("КРАСНОЕ x2"), Lang.t("ЧЁРНОЕ x2"), Lang.t("ЗЕРО x14")},
                new Runnable[]{() -> betIdx = (betIdx + 1) % BETS.length, () -> spin(0), () -> spin(1), () -> spin(2)});
        y = DeveloperTab.hint(ctx, tr, left, y, "Монеты виртуальные. Красное/чёрное x2, зеро x14.", rw, vt, vb);

        int total = (y - startY) + 12;
        host.setMaxScroll(total - h + 8);
        ctx.disableScissor();
    }

    private static void spin(int choice) {
        if (spinning) return;
        int bet = BETS[betIdx % BETS.length];
        if (AdminConfig.casinoCoins < bet) {
            lastResultText = "Недостаточно монет";
            return;
        }
        AdminConfig.casinoCoins -= bet;
        spinBet = bet;
        spinChoice = choice;
        spinning = true;
        spinEnd = System.currentTimeMillis() + 1600;
        lastResult = -1;
        lastResultText = "";
    }
}
