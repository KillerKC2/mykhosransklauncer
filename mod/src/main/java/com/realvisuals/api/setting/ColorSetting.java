package com.realvisuals.api.setting;

/** Цвет в формате 0xRRGGBB (без альфы). */
public class ColorSetting extends Setting<Integer> {
    public static final int[] PRESETS = {
            0xFF8A1F, 0xFFFFFF, 0xFF4D4D, 0x4DA6FF,
            0x44D17A, 0xFFE14D, 0xB06BFF, 0x8A8A93
    };

    public ColorSetting(String id, String label, int defaultRgb) {
        super(id, label, defaultRgb & 0xFFFFFF);
    }

    public int rgb() {
        return value & 0xFFFFFF;
    }

    public int argb() {
        return 0xFF000000 | rgb();
    }

    public void cyclePreset() {
        for (int i = 0; i < PRESETS.length; i++) {
            if (PRESETS[i] == rgb()) {
                set(PRESETS[(i + 1) % PRESETS.length]);
                return;
            }
        }
        set(PRESETS[0]);
    }

    public String hex() {
        return String.format("#%06X", rgb());
    }

    @Override
    public void load(Object raw) {
        if (raw instanceof Number n) set(n.intValue() & 0xFFFFFF);
    }

    @Override
    public Object save() {
        return rgb();
    }
}
