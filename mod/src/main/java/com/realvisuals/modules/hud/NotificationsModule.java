package com.realvisuals.modules.hud;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;

/** Модуль-переключатель: уведомления рисует Notifications, а этот модуль включает их и задаёт цвет. */
public class NotificationsModule extends Module {
    private final BooleanSetting showToggle = addBoolean("toggles", "Уведомлять о модулях", true);
    private final ColorSetting accent = addColor("accent", "Цвет", 0xFF8A1F);

    public NotificationsModule() {
        super("notifications", "Notifications", "Всплывающие уведомления при включении модулей", Category.HUD);
    }

    public boolean showToggle() {
        return showToggle.value();
    }

    public int accentColor() {
        return accent.argb();
    }
}
