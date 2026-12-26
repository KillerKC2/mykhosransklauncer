package com.realvisuals.gui;

import com.realvisuals.core.AdminConfig;
import com.realvisuals.core.ConfigManager;
import com.realvisuals.core.ResourcePackHelper;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.network.packet.s2c.common.ResourcePackSendS2CPacket;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Экран предложения ресурспака от сервера, когда включена функция «Не применять обязательные ресурспаки».
 * Показывает полную ссылку с кнопкой копирования, кнопку «Не применять» (пак не применяется,
 * серверу уходит статус «загружен» — без кика) и «Принять и применить».
 */
public class ResourcePackBypassScreen extends Screen {
    private final ResourcePackSendS2CPacket packet;
    private final Runnable applyVanilla;
    private boolean handled = false;
    private boolean copied = false;

    private int bx, by, bw, bh;
    private int ax, ay, aw, ah;
    private int cpX, cpY, cpW, cpH;

    public ResourcePackBypassScreen(ResourcePackSendS2CPacket packet, Runnable applyVanilla) {
        super(Text.literal("Сервер предлагает ресурспак"));
        this.packet = packet;
        this.applyVanilla = applyVanilla;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int cy = this.height / 2;
        cpW = 220;
        cpH = 18;
        cpX = cx - cpW / 2;
        cpY = cy + 22;
        bw = 214;
        bh = 24;
        bx = cx - bw - 8;
        by = cy + 48;
        aw = 300;
        ah = 20;
        ax = cx - aw / 2;
        ay = cy + 80;
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static List<String> wrap(String s, int maxLen, int maxLines) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        String rest = s;
        while (!rest.isEmpty() && out.size() < maxLines) {
            if (rest.length() <= maxLen) {
                out.add(rest);
                rest = "";
            } else {
                out.add(rest.substring(0, maxLen));
                rest = rest.substring(maxLen);
            }
        }
        if (!rest.isEmpty() && !out.isEmpty()) {
            String last = out.get(out.size() - 1);
            out.set(out.size() - 1, last.substring(0, Math.max(0, last.length() - 1)) + "…");
        }
        return out;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int cx = this.width / 2;
        int cy = this.height / 2;
        ctx.fill(0, 0, this.width, this.height, 0x99000000);
        int w = Math.min(480, this.width - 30);
        int x = cx - w / 2;
        RenderUtil.roundedRect(ctx, x, cy - 92, w, 216, 12, 0xE60B0B15);
        RenderUtil.roundedRect(ctx, x + 8, cy - 84, w - 16, 1, 0, Theme.ACCENT);

        String head = packet.required() ? "Сервер требует ресурспак" : "Сервер предлагает ресурспак";
        ctx.drawCenteredTextWithShadow(this.textRenderer, Text.literal(head), cx, cy - 74, 0xFF22E6FF);

        int y = cy - 58;
        List<String> lines = wrap(packet.url(), 66, 3);
        for (String line : lines) {
            ctx.drawCenteredTextWithShadow(this.textRenderer, Text.literal(line), cx, y, 0xFFB8E8FF);
            y += 11;
        }
        String hash = packet.hash();
        ctx.drawCenteredTextWithShadow(this.textRenderer,
                Text.literal("Хеш: " + (hash.isEmpty() ? "нет" : hash)), cx, y + 2, Theme.TEXT_MUTED);
        y += 16;
        ctx.drawCenteredTextWithShadow(this.textRenderer,
                Text.literal("Функция «Не применять обязательные ресурспаки» включена."), cx, y, Theme.TEXT);
        y += 12;
        ctx.drawCenteredTextWithShadow(this.textRenderer,
                Text.literal("Пак не применится, сервер получит статус «загружен» — без кика."), cx, y, Theme.TEXT_DIM);

        // Кнопка «Копировать ссылку»
        boolean hovCp = in(mouseX, mouseY, cpX, cpY, cpW, cpH);
        RenderUtil.roundedRect(ctx, cpX, cpY, cpW, cpH, 5, hovCp ? Theme.BG_ELEMENT_HOVER : Theme.BG_ELEMENT);
        String cpLabel = copied ? "Ссылка скопирована!" : "Копировать полную ссылку";
        ctx.drawCenteredTextWithShadow(this.textRenderer, Text.literal(cpLabel), cpX + cpW / 2, cpY + 5,
                copied ? Theme.GREEN : (hovCp ? Theme.ACCENT : Theme.TEXT));

        // Кнопка «Не применять» — только когда функция включена
        if (AdminConfig.blockRequiredPacks) {
            boolean hov = in(mouseX, mouseY, bx, by, bw, bh);
            RenderUtil.roundedRect(ctx, bx, by, bw, bh, 7, hov ? Theme.ACCENT : 0xFF14313A);
            ctx.drawCenteredTextWithShadow(this.textRenderer,
                    Text.literal("Не применять (пропустить)"), bx + bw / 2, by + 8, hov ? Theme.ON_DARK : 0xFF9AF6FF);
        }

        // Кнопка «Принять» — обычный путь ванилы
        boolean hovA = in(mouseX, mouseY, ax, ay, aw, ah);
        RenderUtil.roundedRect(ctx, ax, ay, aw, ah, 6, hovA ? Theme.BG_ELEMENT_HOVER : Theme.BG_ELEMENT);
        ctx.drawCenteredTextWithShadow(this.textRenderer,
                Text.literal("Принять и применить как обычно"), ax + aw / 2, ay + 6, Theme.TEXT);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0) {
            double mx = click.x();
            double my = click.y();
            if (in(mx, my, cpX, cpY, cpW, cpH)) {
                copyUrl();
                return true;
            }
            if (AdminConfig.blockRequiredPacks && in(mx, my, bx, by, bw, bh)) {
                handleSkip();
                return true;
            }
            if (in(mx, my, ax, ay, aw, ah)) {
                handleApply();
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    private void copyUrl() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.keyboard != null) {
            mc.keyboard.setClipboard(packet.url());
            copied = true;
        }
    }

    private void handleSkip() {
        if (handled) return;
        handled = true;
        ClickableWidget.playClickSound(this.client == null ? null : this.client.getSoundManager());
        ResourcePackHelper.skip(packet);
        if (this.client != null) this.client.setScreen(null);
    }

    private void handleApply() {
        if (handled) return;
        handled = true;
        ClickableWidget.playClickSound(this.client == null ? null : this.client.getSoundManager());
        if (this.client != null) this.client.setScreen(null);
        applyVanilla.run();
    }

    @Override
    public void close() {
        if (!handled && AdminConfig.blockRequiredPacks) {
            handleSkip();
            return;
        }
        super.close();
    }
}
