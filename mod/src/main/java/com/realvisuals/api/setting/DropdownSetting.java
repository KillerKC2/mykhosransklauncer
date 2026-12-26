package com.realvisuals.api.setting;

import java.util.Arrays;
import java.util.List;

public class DropdownSetting extends Setting<String> {
    public final List<String> options;

    public DropdownSetting(String id, String label, String defaultValue, String... options) {
        super(id, label, defaultValue);
        this.options = Arrays.asList(options);
        if (!this.options.contains(value) && !this.options.isEmpty()) {
            this.value = this.options.get(0);
        }
    }

    public void cycle() {
        if (options.isEmpty()) return;
        int next = (options.indexOf(value) + 1) % options.size();
        set(options.get(next));
    }

    /** Для режимов-переключателей: установить по индексу. */
    public void select(int index) {
        if (index >= 0 && index < options.size()) set(options.get(index));
    }

    @Override
    public void load(Object raw) {
        if (raw instanceof String s && options.contains(s)) set(s);
    }

    @Override
    public Object save() {
        return value;
    }
}
