package com.realvisuals.modules.hud;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Прочность брони и предмета в руке. */
public class ArmorHUDModule extends Module {
    private final BooleanSetting showHand = addBoolean("hand", "Предмет в руке", true);
    private final BooleanSetting showPercent = addBoolean("percent", "Проценты", true);
    private final ColorSetting accent = addColor("accent", "Цвет", 0xFF8A1F);

    public ArmorHUDModule() {
        super("armor", "ArmorHUD", "Прочность брони и предмета в руке", Category.HUD);
    }

    private static final class Row {
        final String name;
        final float pct;

        Row(String name, float pct) {
            this.name = name;
            this.pct = pct;
        }
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        var tr = mc.textRenderer;
        List<Row> rows = new ArrayList<>();
        for (net.minecraft.entity.EquipmentSlot slot : new net.minecraft.entity.EquipmentSlot[]{
                net.minecraft.entity.EquipmentSlot.HEAD, net.minecraft.entity.EquipmentSlot.CHEST,
                net.minecraft.entity.EquipmentSlot.LEGS, net.minecraft.entity.EquipmentSlot.FEET}) {
            addStack(mc.player.getEquippedStack(slot), rows);
        }
        if (showHand.value()) {
            addStack(mc.player.getMainHandStack(), rows);
        }
        if (rows.isEmpty()) return;
        float sc = (float) hudScale();
        int W = 126;
        int rowH = 15;
        int H = rows.size() * rowH + 8;
        int[] p = placeHud(ctx, Math.round(W * sc), Math.round(H * sc), 1, 0.65);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        int acc = accent.argb();
        RenderUtil.roundedRect(ctx, 0, 0, W, H, 6, 0xE814141A);
        int ry = 5;
        for (Row r : rows) {
            String nm = RenderUtil.trim(tr, r.name, 54);
            ctx.drawText(tr, nm, 7, ry, 0xFFE2E2EA, false);
            int barX = 64, barW = 36, barY = ry + 2;
            RenderUtil.roundedRect(ctx, barX, barY, barW, 5, 2, 0xFF2A2A33);
            int fw = Math.max(2, Math.round(barW * r.pct));
            int col = r.pct > 0.5f ? acc : 0xFFFF5A5A;
            RenderUtil.roundedRect(ctx, barX, barY, fw, 5, 2, col);
            if (showPercent.value()) {
                String ps = Math.round(r.pct * 100) + "%";
                ctx.drawText(tr, ps, W - 7 - tr.getWidth(ps), ry - 1, 0xFFC8C8D2, false);
            }
            ry += rowH;
        }
        RenderUtil.pop(ctx);
    }

    private static void addStack(ItemStack st, List<Row> rows) {
        if (st == null || st.isEmpty() || !st.isDamageable()) return;
        int max = st.getMaxDamage();
        if (max <= 0) return;
        float pct = 1f - st.getDamage() / (float) max;
        rows.add(new Row(st.getName().getString(), Math.max(0f, pct)));
    }
}
