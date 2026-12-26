package com.realvisuals.modules.marks;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Виджет кулдаунов предметов (эндер-жемчуг, тотем, щит и т.д.) в правом нижнем углу. */
public class CooldownsModule extends Module {
    private static final class Tracked {
        final String label;
        final Item item;
        final int durationTicks;
        final long[] state = {-1, 0}; // startMs, durationMs

        Tracked(String label, Item item, int durationTicks) {
            this.label = label;
            this.item = item;
            this.durationTicks = durationTicks;
        }
    }

    private final SliderSetting scale = addSlider("scale", "Масштаб", 1.0, 0.7, 1.5, 0.05, "x");
    private final BooleanSetting showReady = addBoolean("ready", "Показывать готовые", false);
    private final ColorSetting accent = addColor("accent", "Акцентный цвет", 0xFF8A1F);

    private final List<Tracked> tracked = new ArrayList<>();
    private final Map<String, String> lastSeen = new LinkedHashMap<>();

    public CooldownsModule() {
        super("cooldowns", "Cooldowns", "Таймеры кулдаунов предметов", Category.MARKS);
        tracked.add(new Tracked("Pearls", Items.ENDER_PEARL, 20));
        tracked.add(new Tracked("Totem", Items.TOTEM_OF_UNDYING, 0));
        tracked.add(new Tracked("Chorus", Items.CHORUS_FRUIT, 20));
        tracked.add(new Tracked("Shield", Items.SHIELD, 100));
        tracked.add(new Tracked("Crossbow", Items.CROSSBOW, 25));
        tracked.add(new Tracked("Firework", Items.FIREWORK_ROCKET, 20));
    }

    @Override
    public void onTick(MinecraftClient mc) {
        lastSeen.clear();
        if (mc.player == null) return;
        long now = System.currentTimeMillis();
        var mgr = mc.player.getItemCooldownManager();
        for (Tracked t : tracked) {
            boolean cooling = mgr.isCoolingDown(new ItemStack(t.item));
            if (cooling) {
                if (t.state[0] < 0) {
                    t.state[0] = now;
                    t.state[1] = Math.max(1, t.durationTicks) * 50L;
                }
                long left = t.state[1] - (now - t.state[0]);
                if (left > 0) {
                    lastSeen.put(t.label, format(left));
                }
            } else {
                t.state[0] = -1;
                if (showReady.value()) lastSeen.put(t.label, "готов");
            }
        }
    }

    private static String format(long ms) {
        long totalSec = (ms + 999) / 1000;
        return String.format("%d:%02d", totalSec / 60, totalSec % 60);
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        if (lastSeen.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        var tr = mc.textRenderer;
        float sc = scale.value().floatValue() * (float) hudScale();
        int W = 112;
        int rowH = 14;
        int H = 22 + lastSeen.size() * (rowH + 2) + 4;
        // по умолчанию — правый нижний угол
        int[] p = placeHud(ctx, Math.round(W * sc), Math.round(H * sc), 1, 1);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        int acc = accent.argb();
        RenderUtil.roundedRect(ctx, 0, 0, W, H, 8, 0xE814141A);
        ctx.drawText(tr, "Cooldowns", 10, 6, 0xFFD0D0DA, false);
        int ry = 20;
        for (Map.Entry<String, String> e : lastSeen.entrySet()) {
            RenderUtil.roundedRect(ctx, 6, ry + 1, 6, 6, 2, acc);
            ctx.drawText(tr, e.getKey(), 16, ry, 0xFFE0E0E8, false);
            String v = e.getValue();
            ctx.drawText(tr, v, W - 8 - tr.getWidth(v), ry, acc, false);
            ry += rowH + 2;
        }
        RenderUtil.pop(ctx);
    }
}
