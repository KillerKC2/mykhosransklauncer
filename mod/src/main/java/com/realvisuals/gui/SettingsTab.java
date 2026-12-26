package com.realvisuals.gui;

import com.realvisuals.core.AdminConfig;
import com.realvisuals.core.ConfigManager;
import com.realvisuals.core.ConfigProfiles;
import com.realvisuals.core.Lang;
import com.realvisuals.core.LicenseRole;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.util.List;

/** Вкладка «Настройки»: размер и цвет меню, анимации, консоль, язык, профили конфигов. */
public final class SettingsTab {
    private static final float[] SCALES = {0.8f, 0.9f, 1.0f, 1.1f, 1.2f, 1.3f};

    private SettingsTab() {
    }

    public static void render(ClickGuiScreen host, DrawContext ctx, TextRenderer tr, int x, int y0, int w, int h, int mouseX, int mouseY, int scroll) {
        ctx.enableScissor(x, y0, x + w, y0 + h);
        int vt = y0, vb = y0 + h;
        int y = y0 - scroll;
        int startY = y;
        int left = x + 2, rw = w - 6;

        y = DeveloperTab.header(ctx, tr, left, y, Lang.t("Внешний вид меню"));
        y = DeveloperTab.buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{Lang.t("Размер меню") + ": " + Math.round(AdminConfig.menuScale * 100) + "% ▾",
                        Lang.t("Тема интерфейса") + ": " + ThemeManager.current().name + " ▾"},
                new Runnable[]{() -> {
                    int idx = 0;
                    for (int i = 0; i < SCALES.length; i++) if (Math.abs(SCALES[i] - AdminConfig.menuScale) < 0.02f) idx = i;
                    AdminConfig.menuScale = SCALES[(idx + 1) % SCALES.length];
                    ConfigManager.save();
                }, () -> {
                    ThemeManager.next();
                    ConfigManager.save();
                }});
        y = DeveloperTab.toggleRow(host, ctx, tr, Lang.t("Анимации интерфейса"), left, y, rw, mouseX, mouseY, vt, vb, AdminConfig.uiAnimations,
                () -> AdminConfig.uiAnimations = !AdminConfig.uiAnimations);
        y = DeveloperTab.toggleRow(host, ctx, tr, Lang.t("Кастомное главное меню"), left, y, rw, mouseX, mouseY, vt, vb, AdminConfig.customMainMenu,
                () -> AdminConfig.customMainMenu = !AdminConfig.customMainMenu);
        y = DeveloperTab.toggleRow(host, ctx, tr, "Не применять ресурспаки сервера", left, y, rw, mouseX, mouseY, vt, vb, AdminConfig.blockRequiredPacks,
                () -> AdminConfig.blockRequiredPacks = !AdminConfig.blockRequiredPacks);
        y = DeveloperTab.hint(ctx, tr, left, y, "При включении серверный ресурспак не применяется: появляется кнопка «Не применять». Работает на всех классах ключей.", rw, vt, vb);
        if (LicenseRole.canUseConsole()) {
            y = DeveloperTab.toggleRow(host, ctx, tr, Lang.t("Консоль в меню"), left, y, rw, mouseX, mouseY, vt, vb, AdminConfig.consoleOpen,
                    () -> AdminConfig.consoleOpen = !AdminConfig.consoleOpen);
        }
        y += 10;

        y = DeveloperTab.header(ctx, tr, left, y, Lang.t("Обратная связь"));
        y = DeveloperTab.btn(host, ctx, tr, "✈ Telegram · @KillerKC2 — написать разработчику", left, y, rw, 24, mouseX, mouseY, vt, vb, () -> {
            try {
                net.minecraft.util.Util.getOperatingSystem().open(new java.net.URI("https://t.me/KillerKC2"));
            } catch (Throwable ignored) {
            }
        });
        y += 10;

        y = DeveloperTab.header(ctx, tr, left, y, Lang.t("Язык"));
        y = DeveloperTab.btn(host, ctx, tr, "ru".equalsIgnoreCase(AdminConfig.language) ? "Язык: Русский ▾" : "Language: English ▾",
                left, y, rw, 22, mouseX, mouseY, vt, vb, () -> {
                    Lang.toggle();
                    ConfigManager.save();
                });
        y += 10;

        y = DeveloperTab.header(ctx, tr, left, y, Lang.t("Профили конфигов"));
        y = DeveloperTab.hint(ctx, tr, left, y, "config/mukhosransk/profiles/*.json — сохраняй и загружай профили настроек.", rw, vt, vb);
        y = DeveloperTab.btn(host, ctx, tr, Lang.t("Сохранить профиль…"), left, y, rw, 22, mouseX, mouseY, vt, vb, () -> {
            SwingUtilities.invokeLater(() -> {
                String name = (String) JOptionPane.showInputDialog(null, "Имя профиля:", "Сохранить профиль", JOptionPane.PLAIN_MESSAGE, null, null, "profile");
                if (name != null && !name.trim().isEmpty()) ConfigProfiles.save(name);
            });
        });
        List<String> profiles = ConfigProfiles.list();
        if (profiles.isEmpty()) {
            y = DeveloperTab.hint(ctx, tr, left, y, "Профилей пока нет.", rw, vt, vb);
        } else {
            for (String p : profiles) {
                if (y + 24 > vt && y < vb) {
                    RenderUtil.roundedRect(ctx, left, y, rw, 24, 6, Theme.BG_CARD);
                    ctx.drawText(tr, RenderUtil.trim(tr, p, Math.max(20, rw - 156)), left + 8, y + 8, Theme.TEXT, false);
                    final String pn = p;
                    DeveloperTab.btn(host, ctx, tr, Lang.t("Загрузить"), left + rw - 148, y + 1, 70, 22, mouseX, mouseY, vt, vb, () -> ConfigProfiles.load(pn));
                    DeveloperTab.btn(host, ctx, tr, Lang.t("Удалить"), left + rw - 74, y + 1, 70, 22, mouseX, mouseY, vt, vb, () -> ConfigProfiles.delete(pn));
                }
                y += 27;
            }
        }
        int total = (y - startY) + 12;
        host.setMaxScroll(total - h + 8);
        ctx.disableScissor();
    }
}
