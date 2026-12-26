package com.realvisuals.api.setting;

public class BooleanSetting extends Setting<Boolean> {
    public BooleanSetting(String id, String label, boolean defaultValue) {
        super(id, label, defaultValue);
    }

    public void toggle() {
        set(!value);
    }

    @Override
    public void load(Object raw) {
        if (raw instanceof Boolean b) set(b);
    }

    @Override
    public Object save() {
        return value;
    }
}
