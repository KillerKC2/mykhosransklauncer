package com.realvisuals.modules.visuals;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.SliderSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.SimpleOption;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * Fullbright: поднимает гамму выше ванильного максимума (1.0).
 * SimpleOption.setValue() обрезает значение валидатором (0..1), поэтому поле value
 * выставляется напрямую через рефлексию (ищем нестатическое не-final поле типа Object).
 * При выключении возвращается исходное значение.
 */
public class FullbrightModule extends Module {
    private final SliderSetting gamma = addSlider("gamma", "Gamma", 10.0, 2.0, 15.0, 0.5);
    private final ColorSetting accent = addColor("accent", "Цвет", 0xFF8A1F);
    private Double originalGamma;
    private Field valueField;

    public FullbrightModule() {
        super("fullbright", "Fullbright", "Повышает яркость мира (гамма > 1), возвращает исходную при выключении", Category.VISUALS);
    }

    private Field findValueField(SimpleOption<?> option) {
        if (valueField != null) return valueField;
        for (Field f : SimpleOption.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) continue;
            if (f.getType() == Object.class) {
                try {
                    f.setAccessible(true);
                    valueField = f;
                    return f;
                } catch (Exception ignored) {
                }
            }
        }
        return null;
    }

    private void forceValue(SimpleOption<Double> opt, double val) {
        try {
            Field f = findValueField(opt);
            if (f != null) {
                f.set(opt, val);
            } else {
                opt.setValue(val); // запасной вариант (будет обрезано до 1.0)
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onEnable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options != null && originalGamma == null) {
            originalGamma = mc.options.getGamma().getValue();
        }
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (client.options == null) return;
        SimpleOption<Double> opt = client.options.getGamma();
        double target = gamma.value();
        Double cur = opt.getValue();
        if (cur == null || Math.abs(cur - target) > 1e-6) {
            forceValue(opt, target);
        }
    }

    @Override
    public void onDisable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options != null && originalGamma != null) {
            forceValue(mc.options.getGamma(), originalGamma);
            mc.options.getGamma().setValue(originalGamma);
        }
        originalGamma = null;
    }
}
