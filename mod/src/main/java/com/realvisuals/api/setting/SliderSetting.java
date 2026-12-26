package com.realvisuals.api.setting;

public class SliderSetting extends Setting<Double> {
    public final double min;
    public final double max;
    public final double step;
    public final String suffix;

    public SliderSetting(String id, String label, double defaultValue, double min, double max, double step, String suffix) {
        super(id, label, defaultValue);
        this.min = min;
        this.max = max;
        this.step = step;
        this.suffix = suffix;
        set(defaultValue);
    }

    public SliderSetting(String id, String label, double defaultValue, double min, double max, double step) {
        this(id, label, defaultValue, min, max, step, "");
    }

    @Override
    public void set(Double newValue) {
        if (newValue == null) return;
        double v = Math.max(min, Math.min(max, newValue));
        if (step > 0) {
            v = min + Math.round((v - min) / step) * step;
            v = Math.max(min, Math.min(max, v));
        }
        super.set(v);
    }

    /** Доля заполнения слайдера 0..1. */
    public double fraction() {
        return (value - min) / (max - min);
    }

    public String displayValue() {
        String s = step >= 1 || Math.abs(value - Math.rint(value)) < 1e-9
                ? String.valueOf((int) Math.round(value))
                : String.format("%.2f", value);
        return s + suffix;
    }

    @Override
    public void load(Object raw) {
        if (raw instanceof Number n) set(n.doubleValue());
    }

    @Override
    public Object save() {
        return value;
    }
}
