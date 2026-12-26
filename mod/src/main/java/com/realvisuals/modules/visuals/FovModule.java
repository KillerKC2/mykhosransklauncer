package com.realvisuals.modules.visuals;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.SliderSetting;
import net.minecraft.client.MinecraftClient;

/** Свой угол обзора (FOV) с восстановлением исходного значения. */
public class FovModule extends Module {
    private final SliderSetting fov = addSlider("fov", "FOV", 90, 30, 110, 1);
    private final ColorSetting accent = addColor("accent", "Цвет", 0xFF8A1F);
    private Integer originalFov;

    public FovModule() {
        super("fov", "FOV", "Свой угол обзора (FOV), восстанавливается при выключении", Category.VISUALS);
    }

    @Override
    public void onEnable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options != null && originalFov == null) {
            originalFov = mc.options.getFov().getValue();
        }
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (client.options == null) return;
        int target = fov.value().intValue();
        if (!Integer.valueOf(target).equals(client.options.getFov().getValue())) {
            client.options.getFov().setValue(target);
        }
    }

    @Override
    public void onDisable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options != null && originalFov != null) {
            mc.options.getFov().setValue(originalFov);
        }
        originalFov = null;
    }
}
