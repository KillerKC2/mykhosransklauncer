package com.realvisuals.modules.utilities;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/** Счётчик предметов в инвентаре: жемчуг, золотые яблоки, тотемы. */
public class ItemCounterModule extends Module {
    private final BooleanSetting pearls = addBoolean("pearls", "Жемчуг Края", true);
    private final BooleanSetting apples = addBoolean("apples", "Золотые яблоки", true);
    private final BooleanSetting totems = addBoolean("totems", "Тотемы", true);
    private final ColorSetting accent = addColor("accent", "Цвет", 0xFF8A1F);

    private volatile int cPearl, cApple, cTotem;

    public ItemCounterModule() {
        super("itemcounter", "ItemCounter", "Счётчик жемчуга, золотых яблок и тотемов в инвентаре", Category.UTILITIES);
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (mc.player == null) return;
        int pearl = 0, apple = 0, totem = 0;
        var inv = mc.player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack st = inv.getStack(i);
            if (st.isEmpty()) continue;
            if (st.isOf(Items.ENDER_PEARL)) pearl += st.getCount();
            else if (st.isOf(Items.GOLDEN_APPLE) || st.isOf(Items.ENCHANTED_GOLDEN_APPLE)) apple += st.getCount();
            else if (st.isOf(Items.TOTEM_OF_UNDYING)) totem += st.getCount();
        }
        ItemStack off = mc.player.getOffHandStack();
        if (!off.isEmpty()) {
            if (off.isOf(Items.TOTEM_OF_UNDYING)) totem += off.getCount();
            else if (off.isOf(Items.ENDER_PEARL)) pearl += off.getCount();
            else if (off.isOf(Items.GOLDEN_APPLE) || off.isOf(Items.ENCHANTED_GOLDEN_APPLE)) apple += off.getCount();
        }
        cPearl = pearl;
        cApple = apple;
        cTotem = totem;
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var tr = mc.textRenderer;
        String[] labels = new String[3];
        int[] counts = new int[3];
        boolean[] show = {pearls.value(), apples.value(), totems.value()};
        String[] all = {"Жемчуг", "Яблоки", "Тотемы"};
        int[] cnt = {cPearl, cApple, cTotem};
        int rows = 0;
        for (int i = 0; i < 3; i++) {
            if (show[i]) {
                labels[rows] = all[i];
                counts[rows] = cnt[i];
                rows++;
            }
        }
        if (rows == 0) return;
        float sc = (float) hudScale();
        int W = 104;
        int rowH = 13;
        int H = rows * rowH + 8;
        int[] p = placeHud(ctx, Math.round(W * sc), Math.round(H * sc), 1, 0.52);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        int acc = accent.argb();
        RenderUtil.roundedRect(ctx, 0, 0, W, H, 6, 0xE814141A);
        int ry = 5;
        for (int i = 0; i < rows; i++) {
            RenderUtil.roundedRect(ctx, 6, ry + 3, 5, 5, 2, acc);
            ctx.drawText(tr, labels[i], 16, ry, 0xFFE4E4EC, false);
            String s = String.valueOf(counts[i]);
            ctx.drawText(tr, s, W - 8 - tr.getWidth(s), ry, acc, false);
            ry += rowH;
        }
        RenderUtil.pop(ctx);
    }
}
