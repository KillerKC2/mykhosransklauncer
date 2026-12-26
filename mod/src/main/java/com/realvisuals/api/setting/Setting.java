package com.realvisuals.api.setting;

import java.util.function.Consumer;

/** Базовый класс настройки модуля. */
public abstract class Setting<T> {
    protected final String id;
    protected final String label;
    protected T value;
    protected Consumer<T> onChange;

    protected Setting(String id, String label, T defaultValue) {
        this.id = id;
        this.label = label;
        this.value = defaultValue;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public T value() {
        return value;
    }

    public void set(T newValue) {
        if (newValue == null) return;
        T clamped = clamp(newValue);
        if (!clamped.equals(this.value)) {
            this.value = clamped;
            if (onChange != null) onChange.accept(clamped);
        }
    }

    /** Восстановление значения из конфига без исключений. */
    public abstract void load(Object raw);

    /** Значение для сериализации в JSON. */
    public abstract Object save();

    public Setting<T> onChange(Consumer<T> listener) {
        this.onChange = listener;
        return this;
    }

    protected T clamp(T value) {
        return value;
    }
}
