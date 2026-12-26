package com.realvisuals.api;

import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.DropdownSetting;
import com.realvisuals.api.setting.Setting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.core.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

/**
 * Базовый класс модуля. Наследуйтесь от него в своём jar-модуле
 * (см. module-template) и зарегистрируйте класс в module.json.
 */
public abstract class Module {
    private final String id;
    private final String name;
    private final String description;
    private final Category category;
    private final List<Setting<?>> settings = new ArrayList<>();

    private boolean enabled = false;
    /** Привязка клавиши: GLFW key code или -1 (не привязана). */
    private int keybind = -1;

    // ---- размещение HUD-виджета (редактор HUD: перетаскивание/масштаб) ----
    private double hudPosX = -1; // доля свободного места по X (0..1); -1 = позиция по умолчанию модуля
    private double hudPosY = -1; // доля свободного места по Y (0..1)
    private double hudScale = 1.0; // пользовательский масштаб из редактора (0.5..2.5)
    private int hudX, hudY, hudW, hudH;
    private boolean hudDrawn = false;

    protected Module(String id, String name, String description, Category category) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.category = category;
    }

    public final String id() {
        return id;
    }

    public final String name() {
        return name;
    }

    public final String description() {
        return description;
    }

    public final Category category() {
        return category;
    }

    public final List<Setting<?>> settings() {
        return settings;
    }

    public final boolean isEnabled() {
        return enabled;
    }

    public final void setEnabled(boolean state) {
        if (this.enabled == state) return;
        this.enabled = state;
        if (state) {
            onEnable();
        } else {
            onDisable();
        }
        ModuleManager.onToggled(this, state);
    }

    public final void toggle() {
        setEnabled(!enabled);
    }

    /** Привязанная клавиша (GLFW key code) или -1. */
    public final int keybind() {
        return keybind;
    }

    public final void setKeybind(int key) {
        this.keybind = key >= 0 ? key : -1;
    }

    // ---- регистрация настроек (вызывается в конструкторе наследника) ----

    protected BooleanSetting addBoolean(String id, String label, boolean def) {
        BooleanSetting s = new BooleanSetting(id, label, def);
        settings.add(s);
        return s;
    }

    protected SliderSetting addSlider(String id, String label, double def, double min, double max, double step) {
        return addSlider(id, label, def, min, max, step, "");
    }

    protected SliderSetting addSlider(String id, String label, double def, double min, double max, double step, String suffix) {
        SliderSetting s = new SliderSetting(id, label, def, min, max, step, suffix);
        settings.add(s);
        return s;
    }

    protected DropdownSetting addDropdown(String id, String label, String def, String... options) {
        DropdownSetting s = new DropdownSetting(id, label, def, options);
        settings.add(s);
        return s;
    }

    protected ColorSetting addColor(String id, String label, int def) {
        ColorSetting s = new ColorSetting(id, label, def);
        settings.add(s);
        return s;
    }

    // ---- размещение HUD (доступно и встроенным, и кастомным модулям) ----

    /** Пользовательский масштаб виджета из редактора HUD (по умолчанию 1.0). */
    public final double hudScale() {
        return hudScale;
    }

    public final void setHudScale(double scale) {
        this.hudScale = Math.max(0.5, Math.min(2.5, scale));
    }

    /** Доля свободного места экрана 0..1; отрицательное значение = позиция по умолчанию. */
    public final double hudPosX() {
        return hudPosX;
    }

    public final double hudPosY() {
        return hudPosY;
    }

    public final boolean hasCustomHudPos() {
        return hudPosX >= 0 && hudPosY >= 0;
    }

    public final void setHudPos(double x, double y) {
        this.hudPosX = Math.max(0, Math.min(1, x));
        this.hudPosY = Math.max(0, Math.min(1, y));
    }

    /** Сбросить позицию и масштаб к значениям по умолчанию. */
    public final void resetHudTransform() {
        this.hudPosX = -1;
        this.hudPosY = -1;
        this.hudScale = 1.0;
    }

    public final void resetHudBounds() {
        this.hudDrawn = false;
    }

    public final boolean hudDrawn() {
        return hudDrawn;
    }

    /** Последние границы виджета на экране: {x, y, ширина, высота}. */
    public final int[] hudBounds() {
        return new int[]{hudX, hudY, hudW, hudH};
    }

    /**
     * Модуль вызывает это в onRenderHud, чтобы HUD-редактор знал его позицию и размер.
     * widgetW/widgetH — ИТОГОВЫЕ размеры на экране (уже умноженные на масштаб).
     * defAnchorX/defAnchorY — позиция по умолчанию (0 = левый/верхний край, 1 = правый/нижний).
     * Возвращает {x, y} верхнего левого угла виджета.
     */
    protected final int[] placeHud(DrawContext ctx, int widgetW, int widgetH, double defAnchorX, double defAnchorY) {
        double ax = hudPosX < 0 ? defAnchorX : hudPosX;
        double ay = hudPosY < 0 ? defAnchorY : hudPosY;
        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();
        int x = (int) Math.round(ax * Math.max(0, sw - widgetW));
        int y = (int) Math.round(ay * Math.max(0, sh - widgetH));
        hudX = x;
        hudY = y;
        hudW = widgetW;
        hudH = widgetH;
        hudDrawn = true;
        return new int[]{x, y};
    }

    // ---- хуки ----

    /** Вызывается при включении (после загрузки конфига — тоже). */
    public void onEnable() {
    }

    public void onDisable() {
    }

    /** Каждый клиентский тик. */
    public void onTick(MinecraftClient client) {
    }

    /** Рендер HUD в игровом мире (и поверх меню). */
    public void onRenderHud(DrawContext ctx, float tickDelta) {
    }

    /** Дополнительный ответ на нажатие клавиши, пока открыто меню. */
    public boolean onKeyPressed(int keyCode) {
        return false;
    }

    // ---- доступ к состоянию для конфига ----

    public final void loadEnabled(boolean value) {
        if (value && !enabled) {
            enabled = true;
            onEnable();
        } else if (!value && enabled) {
            onDisable();
            enabled = false;
        } else {
            enabled = value;
        }
    }

    public final Setting<?> findSetting(String settingId) {
        for (Setting<?> s : settings) {
            if (s.id().equals(settingId)) return s;
        }
        return null;
    }
}
