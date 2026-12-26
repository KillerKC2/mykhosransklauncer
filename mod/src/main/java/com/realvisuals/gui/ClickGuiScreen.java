package com.realvisuals.gui;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.ModuleMeta;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.DropdownSetting;
import com.realvisuals.api.setting.Setting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.core.AdminConfig;
import com.realvisuals.core.LicenseRole;
import com.realvisuals.core.ConfigManager;
import com.realvisuals.core.ExternalModuleLoader;
import com.realvisuals.core.IasIntegration;
import com.realvisuals.core.Lang;
import com.realvisuals.core.ModuleManager;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Главное меню «Мухосранск клиент». Открывается по правому Shift. */
public class ClickGuiScreen extends Screen {
    private static Category selectedCategory = Category.HUD;
    private static boolean configsTab = false;
    private static boolean devTab = false;
    private static boolean streamerTab = false;
    private static boolean hudEditor = false;
    private final Screen parentScreen;

    private static boolean settingsTab = false;
    private static boolean gamesTab = false;
    private static boolean aiTab = false;
    private static boolean resourceTab = false;
    private static boolean pythonTab = false;
    private static boolean updatesTab = false;
    private static boolean skinsTab = false;
    private static int sidebarScroll = 0;
    private static int sidebarMax = 0;
    private int sbLeft, sbRight, sbTop, sbBottom;
    private static float lastScale = 1f;
    private static float lastCx = 0f, lastCy = 0f;


    // анимации
    private final Map<String, Boolean> expanded = new HashMap<>();
    private final Map<String, Float> animHover = new HashMap<>();
    private final Map<String, Float> animExpand = new HashMap<>();
    private final Map<String, Float> animToggle = new HashMap<>();
    private long lastFrame = System.currentTimeMillis();
    private long openedAt = System.currentTimeMillis();
    private float dt = 0.016f;
    private float prevHk = 0f;
    private float sweepAmt = 0f;
    /** Плавно плывущая позиция подсветки выбранной вкладки в сайдбаре. */
    private float sbSelY = Float.NaN;

    private final List<Hotzone> hotzones = new ArrayList<>();

    private String query = "";
    private boolean searchFocused = false;
    private int scroll = 0;
    private int maxScroll = 0;

    private SliderSetting dragSlider;
    private int dragTrackX;
    private int dragTrackW;

    // ---- привязка клавиш и настройки по ПКМ ----
    private final Map<String, int[]> cardRects = new HashMap<>();
    private Module bindModule;
    private String bindMsg = "";
    private long bindMsgAt = 0L;

    // ---- редактор HUD ----
    private Module dragHudModule;
    private int dragGrabDx, dragGrabDy;
    private Module resizeHudModule;
    private double resizeHudStartScale;
    private int resizeHudStartX, resizeHudStartY;

    // ---- RGB-палитра ----
    private static final int PICKER_W = 196;
    private static final int PICKER_H = 268;
    private static final int SV_SIDE = 48;
    private static final int R_OUT = 56;
    private static final int R_IN = 40;
    private ColorSetting pickerSetting;
    private int pickerX, pickerY;
    private float pickerHue, pickerSat, pickerVal;
    private boolean pickerDragSV, pickerDragHue;
    private int pickerDragChannel = -1;

    private int panelX, panelY, panelW, panelH;
    private int contentX, contentY, contentW, contentH;

    public ClickGuiScreen() {
        this(null);
    }

    public ClickGuiScreen(Screen parent) {
        super(Text.literal("Мухосранск клиент"));
        this.parentScreen = parent;
    }

    void setMaxScroll(int v) {
        this.maxScroll = Math.max(0, v);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    interface Action {
        void run();
    }

    private static final class Hotzone {
        final int x, y, w, h;
        final Action action;

        Hotzone(int x, int y, int w, int h, Action action) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.action = action;
        }

        boolean hit(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    void zone(int x, int y, int w, int h, Action action) {
        hotzones.add(new Hotzone(x, y, w, h, action));
    }

    @Override
    protected void init() {
        super.init();
        UiInputs.onSubmit("console", MenuConsole::submit);
    }

    private float anim(Map<String, Float> map, String key, float target) {
        if (!AdminConfig.uiAnimations) {
            map.put(key, target);
            return target;
        }
        float cur = map.getOrDefault(key, 0f);
        float next = cur + (target - cur) * Math.min(1f, this.dt * 16f);
        if (Math.abs(next - target) < 0.002f) next = target;
        map.put(key, next);
        return next;
    }

    private static float easeOut(float t) {
        float c = 1f - Math.max(0f, Math.min(1f, t));
        return 1f - c * c * c;
    }

    // ------------------------------------------------------------------ RENDER

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        hotzones.clear();
        long now = System.currentTimeMillis();
        this.dt = Math.min(0.08f, Math.max(0.001f, (now - lastFrame) / 1000f));
        lastFrame = now;

        if (hudEditor) {
            HackFx.applyTheme(HackFx.update(0f));
            renderHudEditor(ctx, mouseX, mouseY, delta);
            super.render(ctx, mouseX, mouseY, delta);
            return;
        }

        float hk = HackFx.update(this.dt);
        HackFx.applyTheme(hk);
        if (!AdminConfig.hackMode && selectedCategory == Category.HACK) selectedCategory = Category.HUD;
        if (!AdminConfig.hackMode) aiTab = false;
        if (!AdminConfig.adminMode) { devTab = false; pythonTab = false; }
        if (!AdminConfig.streamerMode) streamerTab = false;

        ctx.fillGradient(0, 0, this.width, this.height, 0x99000000, 0xB80A0A0E);
        if (this.client != null && this.client.player != null) {
            ModuleManager.renderHudInMenu(ctx, delta);
        }

        float ms = AdminConfig.menuScale;
        if (ms < 0.75f || ms > 1.3f) ms = 1f;
        panelW = Math.min(780, Math.max(260, (int) ((this.width - 24) / ms)));
        panelH = Math.min(470, Math.max(200, (int) ((this.height - 24) / ms)));
        int scx = this.width / 2;
        int scy = this.height / 2;
        panelX = scx - panelW / 2;
        panelY = scy - panelH / 2;
        int sidebarW = 152;
        contentX = panelX + sidebarW + 16;
        contentY = panelY + 52;
        contentW = panelW - sidebarW - 30;
        contentH = panelH - 62;
        lastScale = ms;
        lastCx = scx;
        lastCy = scy;
        int lmx = (int) toLocalX(mouseX);
        int lmy = (int) toLocalY(mouseY);

        // Плавная смена режима: мягкая световая волна по панели (без тряски и глитча)
        float hkDelta = Math.abs(hk - prevHk);
        prevHk = hk;
        float swap = Math.min(1f, hkDelta / Math.max(0.0005f, this.dt) / 4f);
        sweepAmt = Math.max(swap, sweepAmt * Math.max(0f, 1f - this.dt * 4f));

        float openT = Math.min(1f, (now - openedAt) / 360f);
        float oe = easeOut(openT);
        float openScale = 0.94f + 0.06f * oe;
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(scx, scy);
        m.scale(openScale * ms, openScale * ms);
        m.translate(-scx, -scy);
        m.translate(0f, (1f - oe) * 12f);

        RenderUtil.roundedRect(ctx, panelX + 4, panelY + 8, panelW, panelH, 14, 0x55000000);
        RenderUtil.roundedRect(ctx, panelX - 1, panelY - 1, panelW + 2, panelH + 2, 14, Theme.BORDER);
        RenderUtil.roundedRect(ctx, panelX, panelY, panelW, panelH, 13, Theme.BG_WINDOW);
        RenderUtil.roundedRect(ctx, panelX, panelY, sidebarW, panelH, 13, Theme.BG_SIDEBAR);
        ctx.fill(panelX + sidebarW - 1, panelY + 12, panelX + sidebarW, panelY + panelH - 12, Theme.BORDER);
        drawAccentStrip(ctx, now);

        drawSidebar(ctx, lmx, lmy, sidebarW);
        drawTopBar(ctx, lmx, lmy, sidebarW);

        if (devTab) drawDeveloperTab(ctx, lmx, lmy);
        else if (streamerTab) drawStreamerTab(ctx, lmx, lmy);
        else if (settingsTab) SettingsTab.render(this, ctx, this.textRenderer, contentX, contentY, contentW, contentH, lmx, lmy, scroll);
        else if (gamesTab) GamesTab.render(this, ctx, this.textRenderer, contentX, contentY, contentW, contentH, lmx, lmy, scroll);
        else if (aiTab) AiTab.render(this, ctx, this.textRenderer, contentX, contentY, contentW, contentH, lmx, lmy, scroll);
        else if (resourceTab) ResourceTab.render(this, ctx, this.textRenderer, contentX, contentY, contentW, contentH, lmx, lmy, scroll);
        else if (pythonTab) PythonTab.render(this, ctx, this.textRenderer, contentX, contentY, contentW, contentH, lmx, lmy, scroll);
        else if (configsTab) drawConfigsTab(ctx, lmx, lmy);
        else drawModules(ctx, lmx, lmy);

        String hint = "ПКМ по модулю — настройки   •   СКМ по модулю — привязать клавишу   •   " + Lang.t("RIGHT SHIFT — открыть/закрыть меню   •   ESC — закрыть");
        ctx.drawText(this.textRenderer, hint, panelX + sidebarW + 16, panelY + panelH - 13, Theme.TEXT_MUTED, false);
        if (bindModule != null) {
            String bt = "Привязка: " + bindModule.name() + " — нажми клавишу (Esc — снять привязку)";
            int btw = this.textRenderer.getWidth(bt);
            int btx = contentX + Math.max(0, (contentW - btw) / 2);
            int bty = contentY + contentH - 22;
            RenderUtil.roundedRect(ctx, btx - 8, bty - 5, btw + 16, 18, 6, 0xF0101014);
            ctx.drawText(this.textRenderer, bt, btx, bty, Theme.ACCENT, false);
        } else if (!bindMsg.isEmpty() && System.currentTimeMillis() - bindMsgAt < 2500) {
            ctx.drawText(this.textRenderer, bindMsg, contentX + 4, contentY + contentH - 14, Theme.ACCENT, false);
        }

        if (AdminConfig.consoleOpen && LicenseRole.canUseConsole()) {
            int cW = 250;
            int localRight = (int) toLocalX(this.width);
            int cX = panelX + panelW + 8;
            if (cX + cW > localRight - 4) cX = localRight - cW - 4;
            if (cX < panelX + 60) cX = panelX + 60;
            MenuConsole.render(this, ctx, this.textRenderer, cX, panelY, cW, panelH, lmx, lmy);
        }
        if (sweepAmt > 0.01f) drawSweep(ctx, now);
        m.popMatrix();

        if (hk > 0.02f) {
            String tag = "HACK MODE // ACTIVE";
            ctx.drawText(this.textRenderer, tag, this.width - this.textRenderer.getWidth(tag) - 8, 6,
                    ((int) (hk * 220) << 24) | 0xFF2A55, false);
        }

        if (pickerSetting != null) drawColorPicker(ctx, mouseX, mouseY);
        super.render(ctx, mouseX, mouseY, delta);
    }

    /** Мягкая световая волна, плавно проходящая по панели при смене режима/темы (без тряски и глитча). */
    private void drawSweep(DrawContext ctx, long now) {
        int x0 = panelX + 10, x1 = panelX + panelW - 10;
        int y0 = panelY + 8, y1 = panelY + panelH - 8;
        if (x1 <= x0 || y1 <= y0) return;
        float p = (now % 1100) / 1100f;
        float cx = x0 + (x1 - x0) * p;
        int base = Theme.ACCENT & 0xFFFFFF;
        float half = 80f;
        int from = Math.max(x0, (int) (cx - half));
        int to = Math.min(x1, (int) (cx + half));
        ctx.enableScissor(x0, y0, x1, y1);
        for (int x = from; x < to; x++) {
            float d = Math.abs(x - cx) / half;
            float a = (1f - d * d);
            a = a * a * sweepAmt;
            if (a <= 0.01f) continue;
            int alpha = (int) (a * 64f);
            ctx.fill(x, y0, x + 1, y1, (alpha << 24) | base);
        }
        ctx.disableScissor();
    }

    private void drawAccentStrip(DrawContext ctx, long now) {
        float[] h = ColorUtil.rgbToHsv(Theme.ACCENT & 0xFFFFFF);
        int segs = Math.max(1, (panelW - 28) / 8);
        for (int i = 0; i < segs; i++) {
            double ph = now / 900.0 - i * 0.38;
            float wave = (float) (Math.sin(ph) * 0.5 + 0.5);
            int col = 0xFF000000 | ColorUtil.hsvToRgb(h[0] + 16f * wave, h[1], 0.72f + 0.28f * wave);
            int x0 = panelX + 14 + i * 8;
            ctx.fill(x0, panelY + 2, x0 + 8, panelY + 4, col);
        }
    }

    // ------------------------------------------------------------------ SIDEBAR

    private static final class SideItem {
        final String glyph, label;
        final boolean active;
        final Runnable action;

        SideItem(String glyph, String label, boolean active, Runnable action) {
            this.glyph = glyph;
            this.label = label;
            this.active = active;
            this.action = action;
        }
    }

    private void drawSidebar(DrawContext ctx, int mouseX, int mouseY, int sidebarW) {
        int x = panelX + 10;
        int y = panelY + 10;
        int w = sidebarW - 20;

        RenderUtil.roundedRect(ctx, x, y, w, 32, 8, 0xFF191920);
        RenderUtil.roundedRect(ctx, x + 6, y + 6, 20, 20, 6, Theme.ACCENT);
        String lm = "M";
        ctx.drawText(this.textRenderer, lm, x + 6 + 10 - this.textRenderer.getWidth(lm) / 2, y + 12, Theme.ON_DARK, false);
        ctx.drawText(this.textRenderer, "Мухосранск", x + 32, y + 6, Theme.TEXT, false);
        ctx.drawText(this.textRenderer, "клиент v2.3.3", x + 32, y + 17, Theme.TEXT_MUTED, false);

        java.util.List<SideItem> items = new java.util.ArrayList<>();
        for (Category c : Category.values()) {
            if (c == Category.HACK && !AdminConfig.hackMode) continue;
            boolean act = !configsTab && !devTab && !streamerTab && !settingsTab && !gamesTab && !aiTab && !resourceTab && !pythonTab && !updatesTab && !skinsTab && selectedCategory == c;
            final Category cc = c;
            items.add(new SideItem(glyph(c), Lang.t(c.displayName), act, () -> {
                selectedCategory = cc; configsTab = false; devTab = false; streamerTab = false;
                settingsTab = false; gamesTab = false; aiTab = false; resourceTab = false; pythonTab = false; updatesTab = false; skinsTab = false;
                hudEditor = false; scroll = 0;
            }));
        }
        items.add(new SideItem("⚙", "Configs", configsTab, () -> {
            configsTab = true; devTab = false; streamerTab = false; settingsTab = false;
            gamesTab = false; aiTab = false; resourceTab = false; pythonTab = false; updatesTab = false; skinsTab = false; scroll = 0;
        }));
        items.add(new SideItem("▤", Lang.t("HUD-редактор"), false, () -> {
            hudEditor = true; devTab = false; streamerTab = false; settingsTab = false;
            gamesTab = false; aiTab = false; resourceTab = false; pythonTab = false; updatesTab = false; skinsTab = false;
            pickerSetting = null; dragHudModule = null; resizeHudModule = null;
        }));
        if (AdminConfig.adminMode) {
            items.add(new SideItem("⚡", Lang.t("Разработка"), devTab, () -> {
                devTab = true; configsTab = false; streamerTab = false; settingsTab = false;
                gamesTab = false; aiTab = false; resourceTab = false; pythonTab = false; updatesTab = false; skinsTab = false; scroll = 0;
            }));
        }
        if (AdminConfig.streamerMode) {
            items.add(new SideItem("●", Lang.t("Стример"), streamerTab, () -> {
                streamerTab = true; devTab = false; configsTab = false; settingsTab = false;
                gamesTab = false; aiTab = false; resourceTab = false; pythonTab = false; updatesTab = false; skinsTab = false; scroll = 0;
            }));
        }
        items.add(new SideItem("⚙", Lang.t("Настройки"), settingsTab, () -> {
            settingsTab = true; devTab = false; configsTab = false; streamerTab = false;
            gamesTab = false; aiTab = false; resourceTab = false; pythonTab = false; updatesTab = false; skinsTab = false; scroll = 0;
        }));
        items.add(new SideItem("▦", Lang.t("Ресурсы"), resourceTab, () -> {
            resourceTab = true; settingsTab = false; devTab = false; configsTab = false;
            streamerTab = false; gamesTab = false; aiTab = false; pythonTab = false; updatesTab = false; skinsTab = false; scroll = 0;
        }));
        items.add(new SideItem("❖", Lang.t("Скины"), skinsTab, () -> {
            skinsTab = true; resourceTab = false; settingsTab = false; devTab = false; configsTab = false;
            streamerTab = false; gamesTab = false; aiTab = false; pythonTab = false; updatesTab = false; scroll = 0;
        }));
        items.add(new SideItem("★", Lang.t("Игры"), gamesTab, () -> {
            gamesTab = true; resourceTab = false; settingsTab = false; devTab = false;
            configsTab = false; streamerTab = false; aiTab = false; pythonTab = false; updatesTab = false; skinsTab = false; scroll = 0;
        }));
        if (AdminConfig.hackMode) {
            items.add(new SideItem("✦", Lang.t("ИИ"), aiTab, () -> {
                aiTab = true; gamesTab = false; resourceTab = false; settingsTab = false;
                devTab = false; configsTab = false; streamerTab = false; pythonTab = false; updatesTab = false; skinsTab = false; scroll = 0;
            }));
        }
        if (AdminConfig.adminMode) {
            items.add(new SideItem(">_", "Python", pythonTab, () -> {
                pythonTab = true; aiTab = false; gamesTab = false; resourceTab = false;
                settingsTab = false; devTab = false; configsTab = false; streamerTab = false; updatesTab = false; skinsTab = false; scroll = 0;
            }));
        }
        items.add(new SideItem("✈", Lang.t("Telegram · связь"), false, () -> {
            try {
                Util.getOperatingSystem().open(new java.net.URI("https://t.me/KillerKC2"));
            } catch (Throwable ignored) {
            }
        }));

        int listTop = y + 38;
        int profileH = 44;
        int listBottom = panelY + panelH - profileH - 10;
        sbLeft = panelX + 6;
        sbRight = panelX + sidebarW - 4;
        sbTop = listTop;
        sbBottom = listBottom;
        int itemH = 21, step = 24;
        int viewH = Math.max(1, listBottom - listTop);
        int total = items.size() * step;
        sidebarMax = Math.max(0, total - viewH);
        sidebarScroll = Math.max(0, Math.min(sidebarScroll, sidebarMax));
        ctx.enableScissor(sbLeft, listTop, sbRight, listBottom);
        int activeIdx = -1;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).active) {
                activeIdx = i;
                break;
            }
        }
        float targetY = activeIdx < 0 ? Float.NaN : (listTop - sidebarScroll + activeIdx * step);
        if (Float.isNaN(targetY)) {
            sbSelY = Float.NaN;
        } else if (Float.isNaN(sbSelY)) {
            sbSelY = targetY;
        } else {
            float k = AdminConfig.uiAnimations ? Math.min(1f, this.dt * 14f) : 1f;
            sbSelY += (targetY - sbSelY) * k;
            if (Math.abs(targetY - sbSelY) < 0.25f) sbSelY = targetY;
        }
        // фон неактивных пунктов и зоны кликов
        for (int i = 0; i < items.size(); i++) {
            SideItem it = items.get(i);
            int iy = listTop - sidebarScroll + i * step;
            if (iy + itemH <= listTop || iy >= listBottom) continue;
            boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= iy && mouseY <= iy + itemH;
            float hv = anim(animHover, "sb:" + it.label, hover ? 1f : 0f);
            if (!it.active) {
                RenderUtil.roundedRect(ctx, x, iy, w, itemH, 7, RenderUtil.lerpColor(0xFF15151B, Theme.BG_CARD_HOVER, hv));
            }
            if (iy >= listTop && iy + itemH <= listBottom) zone(x, iy, w, itemH, it.action::run);
        }
        // плавно плывущая подсветка выбранной вкладки
        if (!Float.isNaN(sbSelY)) {
            RenderUtil.roundedRect(ctx, x, Math.round(sbSelY), w, itemH, 7, Theme.ACCENT);
        }
        // тексты (цвет плавно меняется по мере «наезда» подсветки)
        for (int i = 0; i < items.size(); i++) {
            SideItem it = items.get(i);
            int iy = listTop - sidebarScroll + i * step;
            if (iy + itemH <= listTop || iy >= listBottom) continue;
            boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= iy && mouseY <= iy + itemH;
            float cover;
            if (Float.isNaN(sbSelY)) {
                cover = it.active ? 1f : 0f;
            } else {
                cover = Math.max(0f, 1f - Math.abs(sbSelY - iy) / (float) step);
                if (it.active) cover = Math.max(cover, 0.15f * (1f - cover));
            }
            int baseFg = (hover || it.active) ? Theme.ACCENT : Theme.TEXT_DIM;
            int fg = RenderUtil.lerpColor(baseFg, Theme.ON_DARK, cover);
            ctx.drawText(this.textRenderer, it.glyph, x + 9, iy + 7, fg, false);
            ctx.drawText(this.textRenderer, RenderUtil.trim(this.textRenderer, it.label, w - 40), x + 27, iy + 7, fg, false);
        }
        ctx.disableScissor();
        if (sidebarMax > 0) {
            ctx.fill(panelX + sidebarW - 5, listTop, panelX + sidebarW - 4, listBottom, 0x22FFFFFF);
            int th = Math.max(12, viewH * viewH / total);
            int ty = listTop + (viewH - th) * sidebarScroll / Math.max(1, sidebarMax);
            ctx.fill(panelX + sidebarW - 6, ty, panelX + sidebarW - 3, ty + th, Theme.ACCENT);
        }

        int py = panelY + panelH - profileH - 4;
        RenderUtil.roundedRect(ctx, x, py, w, profileH, 10, 0xFF17171D);
        RenderUtil.roundedRect(ctx, x + 8, py + 8, 26, 26, 13, Theme.ACCENT);
        String nick = "Player";
        if (this.client != null && this.client.getSession() != null) nick = this.client.getSession().getUsername();
        if (AdminConfig.hideNickname) nick = "••••••";
        String initial = nick.isEmpty() ? "P" : nick.substring(0, 1).toUpperCase(Locale.ROOT);
        ctx.drawText(this.textRenderer, initial, x + 8 + 13 - this.textRenderer.getWidth(initial) / 2, py + 18, Theme.ON_DARK, false);
        ctx.drawText(this.textRenderer, RenderUtil.trim(this.textRenderer, nick, w - 52), x + 40, py + 11, Theme.TEXT, false);
        ctx.drawText(this.textRenderer, "v2.3.3", x + 40, py + 23, Theme.TEXT_MUTED, false);
    }

    private static String glyph(Category cat) {
        return switch (cat) {
            case HUD -> "◉";
            case VISUALS -> "✦";
            case MARKS -> "▣";
            case UTILITIES -> "◆";
            case HACK -> "☠";
        };
    }

    // ------------------------------------------------------------------ TOP BAR

    private void drawTopBar(DrawContext ctx, int mouseX, int mouseY, int sidebarW) {
        int x = panelX + sidebarW + 16;
        int y = panelY + 14;
        String title;
        if (devTab) title = Lang.t("Разработка");
        else if (streamerTab) title = Lang.t("Стример");
        else if (settingsTab) title = Lang.t("Настройки");
        else if (gamesTab) title = Lang.t("Игры");
        else if (aiTab) title = Lang.t("ИИ");
        else if (resourceTab) title = Lang.t("Ресурсы");
        else if (pythonTab) title = "Python";
        else if (configsTab) title = "Configs";
        else title = Lang.t(selectedCategory.displayName);
        ctx.drawText(this.textRenderer, title, x, y + 4, Theme.TEXT, false);
        int titleW = this.textRenderer.getWidth(title);
        int count = 0;
        for (Module mm : ModuleManager.all()) {
            if (AdminConfig.hackMode || mm.category() != Category.HACK) count++;
        }
        ctx.drawText(this.textRenderer, "·  " + count + " " + Lang.t("модулей"), x + titleW + 8, y + 5, Theme.TEXT_MUTED, false);

        if (LicenseRole.canUseConsole()) {
            int cbx = panelX + panelW - 14 - 150 - 30;
            int cby = y;
            boolean hovC = mouseX >= cbx && mouseX <= cbx + 24 && mouseY >= cby && mouseY <= cby + 24;
            RenderUtil.roundedRect(ctx, cbx, cby, 24, 24, 7, AdminConfig.consoleOpen ? Theme.ACCENT : (hovC ? Theme.BG_ELEMENT_HOVER : 0xFF17171D));
            ctx.drawText(this.textRenderer, ">_", cbx + 4, cby + 8, AdminConfig.consoleOpen ? Theme.ON_DARK : Theme.TEXT_DIM, false);
            zone(cbx, cby, 24, 24, () -> {
                AdminConfig.consoleOpen = !AdminConfig.consoleOpen;
                ConfigManager.save();
            });
        }

        int sw = 150;
        int sx = panelX + panelW - sw - 14;
        int sy = y;
        boolean hover = mouseX >= sx && mouseX <= sx + sw && mouseY >= sy && mouseY <= sy + 24;
        RenderUtil.roundedRect(ctx, sx, sy, sw, 24, 7, searchFocused ? 0xFF1F1F27 : (hover ? 0xFF1B1B22 : 0xFF17171D));
        if (searchFocused) {
            RenderUtil.roundedRect(ctx, sx, sy, sw, 24, 7, Theme.ACCENT);
            RenderUtil.roundedRect(ctx, sx + 1, sy + 1, sw - 2, 22, 6, 0xFF1F1F27);
        }
        String shown = query.isEmpty() ? Lang.t("Поиск...") : query;
        int qx = sx + 9;
        ctx.drawText(this.textRenderer, shown, qx, sy + 8, query.isEmpty() && !searchFocused ? Theme.TEXT_MUTED : Theme.TEXT, false);
        if (searchFocused) {
            int cw = this.textRenderer.getWidth(query);
            if ((System.currentTimeMillis() / 500) % 2 == 0) {
                ctx.fill(qx + cw + 1, sy + 6, qx + cw + 2, sy + 18, Theme.ACCENT);
            }
        }
        zone(sx, sy, sw, 24, () -> {
            searchFocused = true;
            UiInputs.blur();
        });
    }

    // ------------------------------------------------------------------ MODULES

    private boolean matches(Module m) {
        if (query.isEmpty()) return true;
        String q = query.toLowerCase(Locale.ROOT);
        return m.name().toLowerCase(Locale.ROOT).contains(q)
                || m.id().toLowerCase(Locale.ROOT).contains(q)
                || m.description().toLowerCase(Locale.ROOT).contains(q);
    }

    private void drawModules(DrawContext ctx, int mouseX, int mouseY) {
        List<Module> list = new ArrayList<>();
        for (Module m : ModuleManager.byCategory(selectedCategory)) {
            if (matches(m)) list.add(m);
        }

        if (list.isEmpty()) {
            String msg = query.isEmpty() ? "В этой категории пока нет модулей" : "Ничего не найдено по запросу «" + query + "»";
            ctx.drawText(this.textRenderer, msg, contentX + 8, contentY + 12, Theme.TEXT_MUTED, false);
            maxScroll = 0;
            return;
        }

        cardRects.clear();
        ctx.enableScissor(contentX, contentY, contentX + contentW, contentY + contentH);

        int gap = 10;
        int cardW = (contentW - gap) / 2;
        int headerH = 46;
        int settingRowH = 24;
        int y = contentY - scroll;
        int col = 0;
        int rowTop = y;
        int rowMaxH = 0;

        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            boolean wantExp = expanded.getOrDefault(m.id(), false) && !m.settings().isEmpty();
            float expA = anim(animExpand, m.id(), wantExp ? 1f : 0f);
            int cardH = headerH + Math.round((8 + m.settings().size() * settingRowH) * expA);
            int x = contentX + col * (cardW + gap);
            cardRects.put(m.id(), new int[]{x, rowTop, cardW, cardH});
            drawCard(ctx, m, x, rowTop, cardW, cardH, expA, mouseX, mouseY, settingRowH);

            rowMaxH = Math.max(rowMaxH, cardH);
            col++;
            if (col >= 2) {
                col = 0;
                rowTop += rowMaxH + gap;
                rowMaxH = 0;
            }
        }
        int totalH = (rowTop + rowMaxH + scroll) - contentY;
        maxScroll = Math.max(0, totalH - contentH + 8);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        ctx.disableScissor();
    }

    private void drawCard(DrawContext ctx, Module m, int x, int y, int w, int h, float expA, int mouseX, int mouseY, int rowH) {
        boolean on = m.isEnabled();
        boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        float hv = anim(animHover, "card:" + m.id(), hover ? 1f : 0f);
        float tog = anim(animToggle, m.id(), on ? 1f : 0f);

        RenderUtil.roundedRect(ctx, x, y, w, h, 9, RenderUtil.lerpColor(Theme.BG_CARD, Theme.BG_CARD_HOVER, hv));
        if (tog > 0.01f) {
            RenderUtil.roundedRect(ctx, x, y + 8, 3, h - 16, 2, RenderUtil.withAlpha(Theme.ACCENT, tog));
        }

        // Название и описание
        int textX = x + 12;
        int textMax = w - 12 - 40;
        ctx.drawText(this.textRenderer, RenderUtil.trim(this.textRenderer, m.name(), textMax), textX, y + 9, Theme.TEXT, false);
        ModuleMeta meta = ModuleManager.meta(m);
        if (meta.external) {
            int nw = this.textRenderer.getWidth(m.name());
            RenderUtil.roundedRect(ctx, textX + Math.min(nw, textMax) + 5, y + 8, 20, 9, 3, Theme.ACCENT);
            ctx.drawText(this.textRenderer, "EXT", textX + Math.min(nw, textMax) + 7, y + 9, Theme.ON_DARK, false);
        }
        ctx.drawText(this.textRenderer, RenderUtil.trim(this.textRenderer, m.description(), w - 24), textX, y + 22, Theme.TEXT_DIM, false);

        if (!m.settings().isEmpty()) {
            ctx.drawText(this.textRenderer, expA > 0.5f ? "▴" : "▾", x + w - 34, y + 9, Theme.TEXT_MUTED, false);
        }

        // Анимированный тумблер
        int tw = 28, th = 14;
        int tx = x + w - tw - 12;
        int ty = y + 10;
        drawToggle(ctx, tx, ty, tw, th, tog);
        zone(tx - 2, ty - 2, tw + 4, th + 4, m::toggle);

        // Привязка клавиши (СКМ по карточке → нажать клавишу; СКМ → Esc — снять); настройки открываются ПКМ по карточке
        String kbLine = bindModule == m
                ? "Нажми клавишу… (Esc — снять)"
                : (m.keybind() >= 0 ? "Клавиша: " + ModuleManager.keyName(m.keybind()) : "");
        if (!kbLine.isEmpty()) {
            ctx.drawText(this.textRenderer, RenderUtil.trim(this.textRenderer, kbLine, w - 24), textX, y + 34,
                    bindModule == m ? Theme.ACCENT : Theme.TEXT_DIM, false);
        }

        if (expA <= 0.02f) return;

        ctx.enableScissor(x + 1, y + 44, x + w - 1, y + h - 2);
        int sy = y + 46;
        for (Setting<?> s : m.settings()) {
            drawSetting(ctx, s, x + 12, sy, w - 24, rowH, mouseX, mouseY);
            sy += rowH;
        }
        ctx.disableScissor();
    }

    private void drawToggle(DrawContext ctx, int x, int y, int w, int h, float t) {
        RenderUtil.roundedRect(ctx, x, y, w, h, h / 2, RenderUtil.lerpColor(Theme.TRACK, Theme.ACCENT, t));
        int knob = h - 4;
        int kx = x + 2 + Math.round((w - knob - 4) * t);
        RenderUtil.roundedRect(ctx, kx, y + 2, knob, knob, knob / 2, RenderUtil.lerpColor(0xFF9A9AA6, 0xFFFFFFFF, t));
    }

    private void drawSetting(DrawContext ctx, Setting<?> s, int x, int y, int w, int rowH, int mouseX, int mouseY) {
        int labelY = y + 6;
        String label = s.label();
        ctx.drawText(this.textRenderer, label, x, labelY, Theme.TEXT_DIM, false);

        if (s instanceof BooleanSetting b) {
            int tw = 24, th = 12;
            int tx = x + w - tw;
            int ty = y + 4;
            drawToggle(ctx, tx, ty, tw, th, b.value() ? 1f : 0f);
            zone(tx - 2, ty - 3, tw + 4, th + 6, b::toggle);
        } else if (s instanceof SliderSetting sl) {
            String val = sl.displayValue();
            ctx.drawText(this.textRenderer, val, x + w - this.textRenderer.getWidth(val), labelY, Theme.ACCENT, false);
            int trackX = x + 2;
            int trackW = w - 4;
            int trackY = y + 18;
            RenderUtil.roundedRect(ctx, trackX, trackY, trackW, 4, 2, Theme.TRACK);
            int fillW = (int) (trackW * sl.fraction());
            RenderUtil.roundedRect(ctx, trackX, trackY, Math.max(4, fillW), 4, 2, Theme.ACCENT);
            int kx = trackX + fillW;
            RenderUtil.roundedRect(ctx, kx - 4, trackY - 3, 8, 10, 4, 0xFFFFFFFF);
            zone(x, y, w, rowH, () -> {
                dragSlider = sl;
                dragTrackX = trackX;
                dragTrackW = trackW;
                applySlider(mouseX);
            });
        } else if (s instanceof DropdownSetting d) {
            int bw = 96, bh = 16;
            int bx = x + w - bw;
            int by = y + 2;
            boolean hover = mouseX >= bx && mouseX <= bx + bw && mouseY >= by && mouseY <= by + bh;
            RenderUtil.roundedRect(ctx, bx, by, bw, bh, 5, hover ? Theme.BG_ELEMENT_HOVER : Theme.BG_ELEMENT);
            ctx.drawText(this.textRenderer, RenderUtil.trim(this.textRenderer, d.value(), bw - 20), bx + 6, by + 4, Theme.TEXT, false);
            ctx.drawText(this.textRenderer, "▾", bx + bw - 11, by + 4, Theme.ACCENT, false);
            zone(bx, by, bw, bh, d::cycle);
        } else if (s instanceof ColorSetting c) {
            // Палитра RGB: свотч-кружок + HEX, клик открывает кольцо тона и квадрат насыщенности
            int sw = 28, sh = 14;
            int sx = x + w - sw;
            int sy = y + 3;
            String hex = c.hex();
            ctx.drawText(this.textRenderer, hex, sx - this.textRenderer.getWidth(hex) - 6, labelY, Theme.TEXT_MUTED, false);
            RenderUtil.roundedRect(ctx, sx - 1, sy - 1, sw + 2, sh + 2, 7, Theme.BORDER);
            RenderUtil.roundedRect(ctx, sx, sy, sw, sh, 6, c.argb());
            zone(sx - 2, sy - 3, sw + 4, sh + 6, () -> openColorPicker(c, sx + sw / 2, sy + sh + 8));
        }
    }

    private void applySlider(double mouseX) {
        if (dragSlider == null) return;
        double f = (mouseX - dragTrackX) / Math.max(1, dragTrackW);
        f = Math.max(0, Math.min(1, f));
        dragSlider.set(dragSlider.min + f * (dragSlider.max - dragSlider.min));
    }

    // ------------------------------------------------------------------ RGB-ПАЛИТРА

    private int pkCx() {
        return pickerX + PICKER_W / 2;
    }

    private int pkCy() {
        return pickerY + 86;
    }

    private int svX() {
        return pkCx() - SV_SIDE / 2;
    }

    private int svY() {
        return pkCy() - SV_SIDE / 2;
    }

    private int chTrackX() {
        return pickerX + 30;
    }

    private int chTrackW() {
        return PICKER_W - 30 - 52;
    }

    private void openColorPicker(ColorSetting c, int anchorX, int anchorY) {
        pickerSetting = c;
        float[] hsv = ColorUtil.rgbToHsv(c.rgb());
        pickerHue = hsv[0];
        pickerSat = hsv[1];
        pickerVal = hsv[2];
        pickerDragSV = false;
        pickerDragHue = false;
        pickerDragChannel = -1;
        pickerX = Math.max(6, Math.min(this.width - PICKER_W - 6, anchorX - PICKER_W / 2));
        pickerY = Math.max(6, Math.min(this.height - PICKER_H - 6, anchorY));
    }

    private static int channelColor(int rgb, int ch, int val) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        if (ch == 0) r = val;
        else if (ch == 1) g = val;
        else b = val;
        return (r << 16) | (g << 8) | b;
    }

    private void applyPickerSV(double mx, double my) {
        if (pickerSetting == null) return;
        pickerSat = ColorUtil.clamp01((float) ((mx - svX()) / (SV_SIDE - 1)));
        pickerVal = ColorUtil.clamp01((float) (1.0 - (my - svY()) / (SV_SIDE - 1)));
        pickerSetting.set(ColorUtil.hsvToRgb(pickerHue, pickerSat, pickerVal));
    }

    private void applyPickerHue(double mx, double my) {
        if (pickerSetting == null) return;
        double ang = Math.toDegrees(Math.atan2(my - pkCy(), mx - pkCx()));
        if (ang < 0) ang += 360;
        pickerHue = (float) ang;
        pickerSetting.set(ColorUtil.hsvToRgb(pickerHue, pickerSat, pickerVal));
    }

    private void applyPickerChannel(int ch, double mx) {
        if (pickerSetting == null) return;
        float f = ColorUtil.clamp01((float) ((mx - chTrackX()) / chTrackW()));
        int val = Math.round(f * 255f);
        int rgb = channelColor(pickerSetting.rgb(), ch, val);
        pickerSetting.set(rgb);
        float[] hsv = ColorUtil.rgbToHsv(rgb);
        pickerHue = hsv[0];
        pickerSat = hsv[1];
        pickerVal = hsv[2];
    }

    private void drawColorPicker(DrawContext ctx, int mouseX, int mouseY) {
        if (pickerSetting == null) return;
        int x = pickerX, y = pickerY, w = PICKER_W, h = PICKER_H;
        int current = pickerSetting.rgb();

        RenderUtil.roundedRect(ctx, x + 3, y + 5, w, h, 12, 0x55000000);
        RenderUtil.roundedRect(ctx, x - 1, y - 1, w + 2, h + 2, 12, Theme.BORDER);
        RenderUtil.roundedRect(ctx, x, y, w, h, 11, Theme.BG_WINDOW);

        ctx.drawText(this.textRenderer, "Палитра RGB", x + 12, y + 8, Theme.TEXT_DIM, false);
        String hex = String.format("#%06X", current);
        ctx.drawText(this.textRenderer, hex, x + w - 12 - this.textRenderer.getWidth(hex), y + 8, Theme.ACCENT, false);

        // Кольцо тона (кружок)
        int cx = pkCx(), cy = pkCy(), mid = (R_OUT + R_IN) / 2;
        for (int a = 0; a < 360; a += 5) {
            double rad = Math.toRadians(a);
            int dx = (int) Math.round(cx + Math.cos(rad) * mid) - 5;
            int dy = (int) Math.round(cy + Math.sin(rad) * mid) - 5;
            RenderUtil.roundedRect(ctx, dx, dy, 10, 10, 5, 0xFF000000 | ColorUtil.hsvToRgb(a, 1f, 1f));
        }

        // Квадрат насыщенность/яркость внутри кружка
        int sx = svX(), sy = svY();
        for (int i = 0; i < SV_SIDE; i++) {
            float sat = i / (float) (SV_SIDE - 1);
            int top = ColorUtil.hsvToRgb(pickerHue, sat, 1f);
            ctx.fillGradient(sx + i, sy, sx + i + 1, sy + SV_SIDE, 0xFF000000 | top, 0xFF000000);
        }
        ctx.fill(sx - 1, sy - 1, sx + SV_SIDE + 1, sy, Theme.BORDER);
        ctx.fill(sx - 1, sy + SV_SIDE, sx + SV_SIDE + 1, sy + SV_SIDE + 1, Theme.BORDER);
        ctx.fill(sx - 1, sy, sx, sy + SV_SIDE, Theme.BORDER);
        ctx.fill(sx + SV_SIDE, sy, sx + SV_SIDE + 1, sy + SV_SIDE, Theme.BORDER);

        // Маркер на квадрате
        int mkx = sx + Math.round(pickerSat * (SV_SIDE - 1));
        int mky = sy + Math.round((1f - pickerVal) * (SV_SIDE - 1));
        RenderUtil.roundedRect(ctx, mkx - 3, mky - 3, 6, 6, 3, 0xFF000000);
        RenderUtil.roundedRect(ctx, mkx - 2, mky - 2, 4, 4, 2, 0xFFFFFFFF);

        // Маркер на кольце
        double hrad = Math.toRadians(pickerHue);
        int hx = (int) Math.round(cx + Math.cos(hrad) * mid);
        int hy = (int) Math.round(cy + Math.sin(hrad) * mid);
        RenderUtil.roundedRect(ctx, hx - 5, hy - 5, 10, 10, 5, 0xFFFFFFFF);
        RenderUtil.roundedRect(ctx, hx - 3, hy - 3, 6, 6, 3, 0xFF000000 | ColorUtil.hsvToRgb(pickerHue, 1f, 1f));

        // RGB-слайдеры
        int[] ch = {(current >> 16) & 0xFF, (current >> 8) & 0xFF, current & 0xFF};
        String[] names = {"R", "G", "B"};
        int trackX = chTrackX();
        int trackW = chTrackW();
        for (int i = 0; i < 3; i++) {
            int ry = pickerY + 152 + i * 22;
            ctx.drawText(this.textRenderer, names[i], pickerX + 12, ry + 1, Theme.TEXT_DIM, false);
            RenderUtil.roundedRect(ctx, trackX, ry, trackW, 8, 4, Theme.TRACK);
            int fw = Math.max(4, Math.round(trackW * ch[i] / 255f));
            RenderUtil.roundedRect(ctx, trackX, ry, fw, 8, 4, 0xFF000000 | channelColor(current, i, ch[i]));
            RenderUtil.roundedRect(ctx, trackX + fw - 4, ry - 3, 8, 14, 4, 0xFFFFFFFF);
            String vs = String.valueOf(ch[i]);
            ctx.drawText(this.textRenderer, vs, pickerX + w - 12 - this.textRenderer.getWidth(vs), ry, Theme.TEXT, false);
        }

        // Кнопка «Готово»
        int bw2 = 78, bh2 = 22;
        int bx2 = x + w - bw2 - 12;
        int by2 = y + h - bh2 - 10;
        boolean hoverDone = mouseX >= bx2 && mouseX <= bx2 + bw2 && mouseY >= by2 && mouseY <= by2 + bh2;
        RenderUtil.roundedRect(ctx, bx2, by2, bw2, bh2, 6, hoverDone ? Theme.ACCENT : Theme.BG_ELEMENT);
        String done = "Готово";
        ctx.drawText(this.textRenderer, done, bx2 + (bw2 - this.textRenderer.getWidth(done)) / 2, by2 + 7, hoverDone ? Theme.ON_DARK : Theme.TEXT, false);
    }

    // ------------------------------------------------------------------ CONFIGS TAB

    private void drawDeveloperTab(DrawContext ctx, int mouseX, int mouseY) {
        DeveloperTab.render(this, ctx, this.textRenderer, contentX, contentY, contentW, contentH, mouseX, mouseY, scroll);
    }

    private void drawStreamerTab(DrawContext ctx, int mouseX, int mouseY) {
        StreamerTab.render(this, ctx, this.textRenderer, contentX, contentY, contentW, contentH, mouseX, mouseY, scroll);
    }

    /** Обычный режим: только настройки клиента, без создания/подключения кастомных модулей. */
    private void drawUserConfigsTab(DrawContext ctx, int mouseX, int mouseY) {
        int x = contentX;
        int y = contentY;
        int w = contentW;
        ctx.drawText(this.textRenderer, "Настройки клиента", x + 4, y + 2, Theme.TEXT, false);
        ctx.drawText(this.textRenderer, "Создание кастомных модулей доступно только в режиме разработчика (.adminmode).",
                x + 4, y + 18, Theme.TEXT_DIM, false);

        // Тема интерфейса
        int ty = y + 46;
        ctx.drawText(this.textRenderer, "Тема интерфейса:", x + 4, ty + 4, Theme.TEXT_DIM, false);
        String themeLabel = ThemeManager.current().name + "  ▾";
        int tw = 110;
        int tx = x + 130;
        boolean hoverTheme = mouseX >= tx && mouseX <= tx + tw && mouseY >= ty && mouseY <= ty + 22;
        RenderUtil.roundedRect(ctx, tx, ty, tw, 22, 6, hoverTheme ? Theme.BG_ELEMENT_HOVER : Theme.BG_ELEMENT);
        RenderUtil.roundedRect(ctx, tx + tw + 10, ty + 4, 14, 14, 4, Theme.ACCENT);
        ctx.drawText(this.textRenderer, themeLabel, tx + (tw - this.textRenderer.getWidth(themeLabel)) / 2, ty + 7, Theme.ACCENT, false);
        zone(tx, ty, tw, 22, () -> {
            ThemeManager.next();
            ConfigManager.save();
        });

        int by = ty + 36;
        int bx = x;
        bx = button(ctx, "Сохранить конфиг", bx, by, 112, 22, mouseX, mouseY, ConfigManager::save);
        if (IasIntegration.available()) {
            button(ctx, "Аккаунты (IAS)", bx + 8, by, 124, 22, mouseX, mouseY, () -> IasIntegration.openAccounts(this));
        }
        ctx.drawText(this.textRenderer, "Тема, аккаунты и описание клиента — здесь. Модули и разработка — в .adminmode.",
                x + 4, by + 36, Theme.TEXT_MUTED, false);
    }

    private void drawConfigsTab(DrawContext ctx, int mouseX, int mouseY) {
        if (!AdminConfig.adminMode) {
            drawUserConfigsTab(ctx, mouseX, mouseY);
            return;
        }
        int x = contentX;
        int y = contentY;
        int w = contentW;
        ctx.drawText(this.textRenderer, "Кастомные модули", x + 4, y + 2, Theme.TEXT, false);

        String[] lines = {
                        "Положи папку или настоящий .zip с module.json и .java в папку ниже и нажми «Перезагрузить модули» —",
                        "модуль появится в списке категории. Нужен JDK 21 (лаунчер ставит его сам).",
        };
        for (int i = 0; i < lines.length; i++) {
            ctx.drawText(this.textRenderer, lines[i], x + 4, y + 18 + i * 11, Theme.TEXT_DIM, false);
        }

        // Путь
        RenderUtil.roundedRect(ctx, x, y + 46, w, 24, 6, 0xFF15151B);
        ctx.drawText(this.textRenderer, RenderUtil.trim(this.textRenderer, ConfigManager.modulesDir().toString(), w - 16), x + 8, y + 54, Theme.TEXT_MUTED, false);

        // Кнопки
        int bx = x;
        int by = y + 78;
        bx = button(ctx, "Открыть папку модулей", bx, by, 150, 22, mouseX, mouseY,
                () -> Util.getOperatingSystem().open(ConfigManager.modulesDir().toFile()));
        bx = button(ctx, "Открыть mods", bx + 8, by, 110, 22, mouseX, mouseY,
                () -> Util.getOperatingSystem().open(this.client.runDirectory.toPath().resolve("mods").toFile()));
        bx = button(ctx, "Перезагрузить модули", bx + 8, by, 140, 22, mouseX, mouseY, () -> {
            ExternalModuleLoader.reload();
            ConfigManager.save();
        });
        button(ctx, "Сохранить конфиг", bx + 8, by, 112, 22, mouseX, mouseY, ConfigManager::save);

        // Тема интерфейса
        int ty = by + 32;
        ctx.drawText(this.textRenderer, "Тема интерфейса:", x + 4, ty + 4, Theme.TEXT_DIM, false);
        String themeLabel = ThemeManager.current().name + "  ▾";
        int tw = 110;
        int tx = x + 130;
        boolean hoverTheme = mouseX >= tx && mouseX <= tx + tw && mouseY >= ty && mouseY <= ty + 22;
        RenderUtil.roundedRect(ctx, tx, ty, tw, 22, 6, hoverTheme ? Theme.BG_ELEMENT_HOVER : Theme.BG_ELEMENT);
        RenderUtil.roundedRect(ctx, tx + tw + 10, ty + 4, 14, 14, 4, Theme.ACCENT);
        ctx.drawText(this.textRenderer, themeLabel, tx + (tw - this.textRenderer.getWidth(themeLabel)) / 2, ty + 7, Theme.ACCENT, false);
        zone(tx, ty, tw, 22, () -> {
            ThemeManager.next();
            ConfigManager.save();
        });

        // Интеграция с In-Game Account Switcher: кнопка открытия экрана аккаунтов
        if (IasIntegration.available()) {
            button(ctx, "Аккаунты (IAS)", tx + tw + 32, ty, 124, 22, mouseX, mouseY,
                    () -> IasIntegration.openAccounts(this));
        }

        // Отчёт загрузчика
        int ry = by + 66;
        ctx.drawText(this.textRenderer, "Загруженные внешние модули (Отсоединить — выгрузить из игры):", x + 4, ry, Theme.TEXT_DIM, false);
        ry += 14;
        List<ExternalModuleLoader.LoadedModule> report = ExternalModuleLoader.report();
        ctx.enableScissor(contentX, ry, contentX + contentW, contentY + contentH - 16);
        if (report.isEmpty()) {
            ctx.drawText(this.textRenderer, "Пока пусто — модулей в папке modules нет.", x + 4, ry, Theme.TEXT_MUTED, false);
        } else {
            for (ExternalModuleLoader.LoadedModule r : report) {
                if (ry > contentY + contentH) break;
                int ubw = 104, ubh = 20;
                int ubx = x + w - ubw - 6, uby = ry + 5;
                RenderUtil.roundedRect(ctx, x, ry, w, 30, 6, Theme.BG_CARD);
                String title = RenderUtil.trim(this.textRenderer, r.name + "  " + r.version + "  от " + r.author, w - 16 - ubw - 6);
                ctx.drawText(this.textRenderer, title, x + 8, ry + 5, Theme.TEXT, false);
                String status = r.ok ? "OK — " + r.fileName : "Ошибка: " + r.message;
                ctx.drawText(this.textRenderer, RenderUtil.trim(this.textRenderer, status, w - 16 - ubw - 6), x + 8, ry + 16, r.ok ? Theme.GREEN : Theme.RED, false);
                boolean hovUn = mouseX >= ubx && mouseX <= ubx + ubw && mouseY >= uby && mouseY <= uby + ubh;
                RenderUtil.roundedRect(ctx, ubx, uby, ubw, ubh, 5, hovUn ? Theme.RED : 0xFF6E2A2A);
                String ul = "Отсоединить";
                ctx.drawText(this.textRenderer, ul, ubx + (ubw - this.textRenderer.getWidth(ul)) / 2, uby + 6, hovUn ? Theme.ON_DARK : Theme.TEXT, false);
                final String fileToUnload = r.fileName;
                zone(ubx, uby, ubw, ubh, () -> ExternalModuleLoader.unload(fileToUnload));
                ry += 34;
            }
        }
        ctx.disableScissor();
    }

    // ------------------------------------------------------------------ HUD EDITOR

    private Module hudModuleAt(double mouseX, double mouseY) {
        List<Module> all = ModuleManager.all();
        for (int i = all.size() - 1; i >= 0; i--) {
            Module m = all.get(i);
            if (!m.isEnabled() || !m.hudDrawn()) continue;
            int[] b = m.hudBounds();
            if (mouseX >= b[0] && mouseX <= b[0] + b[2] && mouseY >= b[1] && mouseY <= b[1] + b[3]) return m;
        }
        return null;
    }

    private void renderHudEditor(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fillGradient(0, 0, this.width, this.height, 0x55000000, 0x880A0A0E);
        for (int gx = 0; gx < this.width; gx += 32) ctx.fill(gx, 0, gx + 1, this.height, 0x10FFFFFF);
        for (int gy = 0; gy < this.height; gy += 32) ctx.fill(0, gy, this.width, gy + 1, 0x10FFFFFF);

        ModuleManager.renderHudInMenu(ctx, delta);

        Module hover = hudModuleAt(mouseX, mouseY);
        boolean any = false;
        for (Module m : ModuleManager.all()) {
            if (!m.isEnabled() || !m.hudDrawn()) continue;
            any = true;
            int[] b = m.hudBounds();
            int bx = b[0] - 3, by = b[1] - 3, bw = b[2] + 6, bh = b[3] + 6;
            boolean active = m == dragHudModule || m == resizeHudModule;
            int col = active ? Theme.ACCENT : (m == hover ? 0xFFFFB36B : 0x80FF8A1F);
            ctx.fill(bx, by, bx + bw, by + 1, col);
            ctx.fill(bx, by + bh - 1, bx + bw, by + bh, col);
            ctx.fill(bx, by, bx + 1, by + bh, col);
            ctx.fill(bx + bw - 1, by, bx + bw, by + bh, col);
            String label = m.name() + "  " + Math.round(m.hudScale() * 100) + "%";
            int lw = this.textRenderer.getWidth(label) + 10;
            int ly = Math.max(2, by - 13);
            RenderUtil.roundedRect(ctx, bx, ly, lw, 12, 3, col);
            ctx.drawText(this.textRenderer, label, bx + 5, ly + 2, Theme.ON_DARK, false);
            RenderUtil.roundedRect(ctx, bx + bw - 11, by + bh - 11, 14, 14, 4, col);
            ctx.drawText(this.textRenderer, "◢", bx + bw - 9, by + bh - 9, Theme.ON_DARK, false);
        }

        // верхняя панель подсказки
        int bw = Math.min(620, this.width - 24);
        int bx = (this.width - bw) / 2;
        RenderUtil.roundedRect(ctx, bx, 10, bw, 42, 10, Theme.BG_WINDOW);
        RenderUtil.roundedRect(ctx, bx, 10, 4, 42, 2, Theme.ACCENT);
        ctx.drawText(this.textRenderer, "РЕДАКТОР HUD", bx + 14, 15, Theme.ACCENT, false);
        String hint = any
                ? "Тяни — двигать · колесо или уголок ◢ — размер · ПКМ — сброс · ESC — выход"
                : "Включи HUD-модули в меню, чтобы их двигать · ESC — выход";
        ctx.drawText(this.textRenderer, RenderUtil.trim(this.textRenderer, hint, bw - 28), bx + 14, 30, Theme.TEXT_DIM, false);
    }

    private int button(DrawContext ctx, String label, int x, int y, int w, int h, int mouseX, int mouseY, Action action) {
        boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        float hv = anim(animHover, "btn:" + label, hover ? 1f : 0f);
        RenderUtil.roundedRect(ctx, x, y, w, h, 6, RenderUtil.lerpColor(Theme.BG_ELEMENT, Theme.ACCENT, hv));
        int fg = RenderUtil.lerpColor(Theme.TEXT, Theme.ON_DARK, hv);
        ctx.drawText(this.textRenderer, label, x + (w - this.textRenderer.getWidth(label)) / 2, y + (h - 8) / 2, fg, false);
        zone(x, y, w, h, action);
        return x + w;
    }

    // ------------------------------------------------------------------ INPUT

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();

        // 0. Открытая RGB-палитра перехватывает ввод
        if (pickerSetting != null) {
            if (click.button() != 0) {
                pickerSetting = null;
                ConfigManager.save();
                return true;
            }
            int bw2 = 78, bh2 = 22;
            int bx2 = pickerX + PICKER_W - bw2 - 12;
            int by2 = pickerY + PICKER_H - bh2 - 10;
            if (mouseX >= bx2 && mouseX <= bx2 + bw2 && mouseY >= by2 && mouseY <= by2 + bh2) {
                pickerSetting = null;
                ConfigManager.save();
                return true;
            }
            double dx = mouseX - pkCx(), dy = mouseY - pkCy();
            double dist = Math.sqrt(dx * dx + dy * dy);
            if (dist >= R_IN - 4 && dist <= R_OUT + 4) {
                pickerDragHue = true;
                applyPickerHue(mouseX, mouseY);
                return true;
            }
            int sx = svX(), sy = svY();
            if (mouseX >= sx - 2 && mouseX <= sx + SV_SIDE + 2 && mouseY >= sy - 2 && mouseY <= sy + SV_SIDE + 2) {
                pickerDragSV = true;
                applyPickerSV(mouseX, mouseY);
                return true;
            }
            for (int i = 0; i < 3; i++) {
                int ry = pickerY + 152 + i * 22;
                if (mouseY >= ry - 5 && mouseY <= ry + 13 && mouseX >= chTrackX() - 4 && mouseX <= chTrackX() + chTrackW() + 4) {
                    pickerDragChannel = i;
                    applyPickerChannel(i, mouseX);
                    return true;
                }
            }
            pickerSetting = null;
            ConfigManager.save();
            return true;
        }

        if (hudEditor) {
            if (click.button() == 1) {
                Module m = hudModuleAt(mouseX, mouseY);
                if (m != null) {
                    m.resetHudTransform();
                    ConfigManager.save();
                    return true;
                }
            }
            if (click.button() == 0) {
                Module m = hudModuleAt(mouseX, mouseY);
                if (m != null) {
                    int[] b = m.hudBounds();
                    if (mouseX >= b[0] + b[2] - 12 && mouseY >= b[1] + b[3] - 12) {
                        resizeHudModule = m;
                        resizeHudStartScale = m.hudScale();
                        resizeHudStartX = (int) mouseX;
                        resizeHudStartY = (int) mouseY;
                    } else {
                        dragHudModule = m;
                        dragGrabDx = (int) mouseX - b[0];
                        dragGrabDy = (int) mouseY - b[1];
                    }
                    return true;
                }
            }
            return super.mouseClicked(click, doubled);
        }

        double rmx = toLocalX(mouseX);
        double rmy = toLocalY(mouseY);
        if (click.button() == 1 || click.button() == 2) {
            Module card = cardHeaderAt(rmx, rmy);
            if (bindModule != null && click.button() == 1 && card == null) {
                bindModule = null;
                return true;
            }
            if (card != null) {
                if (click.button() == 1) {
                    // ПКМ по карточке — открыть/закрыть настройки модуля
                    if (!card.settings().isEmpty()) {
                        expanded.put(card.id(), !expanded.getOrDefault(card.id(), false));
                    }
                } else {
                    // СКМ по карточке — режим привязки клавиши (следующая клавиша; Esc — снять привязку)
                    bindModule = card;
                    bindMsg = "";
                    UiInputs.blur();
                    searchFocused = false;
                }
                return true;
            }
            return false;
        }

        if (click.button() == 0) {
            double lmx = toLocalX(mouseX);
            double lmy = toLocalY(mouseY);
            if (searchFocused) {
                boolean insideSearch = false;
                for (Hotzone z : hotzones) {
                    if (z.hit(lmx, lmy)) insideSearch = true;
                }
                searchFocused = insideSearch;
            }
            UiInputs.blur();
            for (int i = hotzones.size() - 1; i >= 0; i--) {
                Hotzone z = hotzones.get(i);
                if (z.hit(lmx, lmy)) {
                    z.action.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (pickerSetting != null) {
            if (pickerDragSV) applyPickerSV(click.x(), click.y());
            if (pickerDragHue) applyPickerHue(click.x(), click.y());
            if (pickerDragChannel >= 0) applyPickerChannel(pickerDragChannel, click.x());
            return true;
        }
        if (hudEditor) {
            if (resizeHudModule != null) {
                double delta = (((int) click.x() - resizeHudStartX) + ((int) click.y() - resizeHudStartY)) / 180.0;
                resizeHudModule.setHudScale(resizeHudStartScale + delta);
                return true;
            }
            if (dragHudModule != null && dragHudModule.hudDrawn()) {
                int[] b = dragHudModule.hudBounds();
                double nx = click.x() - dragGrabDx;
                double ny = click.y() - dragGrabDy;
                double ax = nx / Math.max(1, this.width - b[2]);
                double ay = ny / Math.max(1, this.height - b[3]);
                dragHudModule.setHudPos(ax, ay);
                return true;
            }
            return true;
        }
        if (dragSlider != null) {
            applySlider(click.x());
            return true;
        }
        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (pickerSetting != null && (pickerDragSV || pickerDragHue || pickerDragChannel >= 0)) {
            pickerDragSV = false;
            pickerDragHue = false;
            pickerDragChannel = -1;
            ConfigManager.save();
            return true;
        }
        if (hudEditor) {
            if (dragHudModule != null || resizeHudModule != null) {
                dragHudModule = null;
                resizeHudModule = null;
                ConfigManager.save();
                return true;
            }
            return super.mouseReleased(click);
        }
        if (dragSlider != null) {
            dragSlider = null;
            ConfigManager.save();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (pickerSetting != null) return true;
        if (hudEditor) {
            Module m = hudModuleAt(mouseX, mouseY);
            if (m != null) {
                m.setHudScale(m.hudScale() + (verticalAmount > 0 ? 0.05 : -0.05));
                ConfigManager.save();
            }
            return true;
        }
        double lmx = toLocalX(mouseX);
        double lmy = toLocalY(mouseY);
        if (lmx >= sbLeft && lmx <= sbRight && lmy >= sbTop && lmy <= sbBottom && sidebarMax > 0) {
            sidebarScroll = Math.max(0, Math.min(sidebarMax, sidebarScroll - (int) (verticalAmount * 20)));
            return true;
        }
        if (lmx >= contentX && lmy >= contentY && lmy <= contentY + contentH) {
            scroll = Math.max(0, Math.min(maxScroll, scroll - (int) (verticalAmount * 26)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    /** Карточка модуля (шапка 46px) под локальными координатами мыши, если открыта вкладка модулей. */
    private Module cardHeaderAt(double mx, double my) {
        if (configsTab || devTab || streamerTab || settingsTab || gamesTab || aiTab || resourceTab || pythonTab || updatesTab) return null;
        if (mx < contentX || mx > contentX + contentW || my < contentY || my > contentY + contentH) return null;
        for (Module m : ModuleManager.byCategory(selectedCategory)) {
            int[] r = cardRects.get(m.id());
            if (r == null) continue;
            if (mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + 46) return m;
        }
        return null;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int keyCode = input.key();
        if (bindModule != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                bindModule.setKeybind(-1);
                bindMsg = "Привязка снята: " + bindModule.name();
            } else {
                bindModule.setKeybind(keyCode);
                bindMsg = "Привязано: " + bindModule.name() + " → " + ModuleManager.keyName(keyCode);
            }
            bindMsgAt = System.currentTimeMillis();
            ConfigManager.save();
            bindModule = null;
            return true;
        }
        if (pickerSetting != null && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            pickerSetting = null;
            ConfigManager.save();
            return true;
        }
        if (hudEditor && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            hudEditor = false;
            dragHudModule = null;
            resizeHudModule = null;
            ConfigManager.save();
            return true;
        }
        if (UiInputs.anyFocused()) {
            UiInputs.handleKey(keyCode);
            return true;
        }
        if (searchFocused) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (!query.isEmpty()) query = query.substring(0, query.length() - 1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) {
                searchFocused = false;
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (UiInputs.anyFocused()) {
            UiInputs.handleChar(input.asString());
            return true;
        }
        if (searchFocused && query.length() < 32) {
            String typed = input.asString();
            if (!typed.isEmpty() && typed.charAt(0) >= 32) {
                query += typed;
                scroll = 0;
                return true;
            }
        }
        return super.charTyped(input);
    }

    @Override
    public void close() {
        hudEditor = false;
        bindModule = null;
        pickerSetting = null;
        dragHudModule = null;
        resizeHudModule = null;
        UiInputs.blur();
        searchFocused = false;
        ConfigManager.save();
        ThemeManager.apply(ThemeManager.currentId());
        Screen p = parentScreen;
        super.close();
        if (p != null && this.client != null) {
            this.client.setScreen(p);
        }
    }

    void focusConsoleInput() {
        searchFocused = false;
        UiInputs.focus("console");
    }

    private float toLocalX(double sx) {
        return (float) (lastCx + (sx - lastCx) / Math.max(0.01f, lastScale));
    }

    private float toLocalY(double sy) {
        return (float) (lastCy + (sy - lastCy) / Math.max(0.01f, lastScale));
    }

    private double toScreenX(double lx) {
        return lastCx + (lx - lastCx) * lastScale;
    }

    private double toScreenY(double ly) {
        return lastCy + (ly - lastCy) * lastScale;
    }
}
