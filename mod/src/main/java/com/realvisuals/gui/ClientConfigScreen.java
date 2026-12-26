package com.realvisuals.gui;

import com.realvisuals.core.AdminConfig;
import com.realvisuals.core.ConfigManager;
import com.realvisuals.core.IasIntegration;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/** Экран настроек клиента для ModMenu (кнопка «Настроить» у мода в списке модов). */
public class ClientConfigScreen extends Screen {
    private final Screen parent;

    public ClientConfigScreen(Screen parent) {
        super(Text.literal("Мухосранск клиент"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = 64;
        addDrawableChild(ButtonWidget.builder(Text.literal("Открыть меню клиента (Right Shift)"), b -> {
            if (this.client != null) this.client.setScreen(new ClickGuiScreen(this));
        }).dimensions(cx - 120, y, 240, 20).build());
        y += 24;
        addDrawableChild(ButtonWidget.builder(Text.literal("Тема: " + ThemeManager.current().name + " (сменить)"), b -> {
            ThemeManager.next();
            ConfigManager.save();
            b.setMessage(Text.literal("Тема: " + ThemeManager.current().name + " (сменить)"));
        }).dimensions(cx - 120, y, 240, 20).build());
        y += 24;
        addDrawableChild(ButtonWidget.builder(Text.literal("Открыть папку модулей"), b -> {
            Util.getOperatingSystem().open(ConfigManager.modulesDir().toFile());
        }).dimensions(cx - 120, y, 240, 20).build());
        y += 24;
        if (IasIntegration.available()) {
            addDrawableChild(ButtonWidget.builder(Text.literal("Аккаунты (In-Game Account Switcher)"), b -> {
                if (!IasIntegration.openAccounts(this)) {
                    // экран IAS закрылся раньше времени — вернёмся
                }
            }).dimensions(cx - 120, y, 240, 20).build());
            y += 24;
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> {
            if (this.client != null) this.client.setScreen(parent);
        }).dimensions(cx - 120, y, 240, 20).build());
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        ctx.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 24, 0xFFFFFFFF);
        String desc = AdminConfig.description == null || AdminConfig.description.isEmpty()
                ? "Визуальный клиент «Мухосранск»" : AdminConfig.description;
        ctx.drawCenteredTextWithShadow(this.textRenderer, Text.literal(desc), this.width / 2, 40, 0xFF9A9AA6);
    }

    @Override
    public void close() {
        if (this.client != null) this.client.setScreen(parent);
    }
}
