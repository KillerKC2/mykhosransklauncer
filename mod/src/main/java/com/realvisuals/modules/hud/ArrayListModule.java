package com.realvisuals.modules.hud;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.DropdownSetting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.core.ModuleManager;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ArrayListModule extends Module {
    private final DropdownSetting sort = addDropdown("sort", "Сортировка", "По длине", "По длине", "По алфавиту");
    private final SliderSetting scale = addSlider("scale", "Масштаб", 1.0, 0.6, 1.5, 0.05, "x");
    private final ColorSetting accent = addColor("accent", "Акцентный цвет", 0xFF8A1F);

    public ArrayListModule() {
        super("arraylist", "ArrayList", "Список включённых модулей на экране", Category.HUD);
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var tr = mc.textRenderer;
        List<Module> on = new ArrayList<>();
        for (Module m : ModuleManager.all()) {
            if (m.isEnabled() && m != this) on.add(m);
        }
        if (on.isEmpty()) return;
        if (sort.value().equals("По длине")) {
            on.sort(Comparator.comparingInt((Module m) -> -tr.getWidth(m.name())));
        } else {
            on.sort(Comparator.comparing(Module::name));
        }
        float sc = scale.value().floatValue() * (float) hudScale();
        int maxW = 0;
        for (Module m : on) maxW = Math.max(maxW, tr.getWidth(m.name()) + 16);
        int rowH = 14;
        int totalH = on.size() * (rowH + 1) - 1;
        // по умолчанию — правый верхний угол
        int[] p = placeHud(ctx, Math.round(maxW * sc), Math.round(totalH * sc), 1, 0);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        int acc = accent.argb();
        int y = 0;
        for (Module m : on) {
            String name = m.name();
            int w = tr.getWidth(name) + 16;
            int x = maxW - w;
            RenderUtil.roundedRect(ctx, x, y, w, rowH, 3, 0xC014141A);
            ctx.fill(x + w - 3, y + 2, x + w - 1, y + rowH - 2, acc);
            ctx.drawText(tr, name, x + 6, y + 3, 0xFFE8E8F0, false);
            y += rowH + 1;
        }
        RenderUtil.pop(ctx);
    }
}
