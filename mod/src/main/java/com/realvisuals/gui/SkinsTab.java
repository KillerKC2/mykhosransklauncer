package com.realvisuals.gui;

import com.realvisuals.core.Lang;
import com.realvisuals.core.SkinManager;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Util;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Вкладка «Скины»: каталог (MC-Heads/Minotar), свои PNG из папки и загрузка по URL. */
public final class SkinsTab {
    private static volatile String status = "Выбери скин из каталога или загрузи свой PNG 64×64";
    private static volatile boolean busy = false;

    private SkinsTab() {
    }

    public static void render(ClickGuiScreen host, DrawContext ctx, TextRenderer tr, int x, int y0, int w, int h,
                              int mouseX, int mouseY, int scroll) {
        UiInputs.onSubmit("skinQuery", SkinsTab::useInput);
        ctx.enableScissor(x, y0, x + w, y0 + h);
        int vt = y0, vb = y0 + h;
        int y = y0 - scroll;
        int startY = y;
        int left = x + 2, rw = w - 6;

        y = DeveloperTab.header(ctx, tr, left, y, "Система скинов");
        y = DeveloperTab.hint(ctx, tr, left, y, "Скин применяется к твоему игроку локально. Свои PNG 64×64 клади в config/mukhosransk/skins.", rw, vt, vb);
        y = DeveloperTab.hint(ctx, tr, left, y, "Активный скин: " + (SkinManager.selectedName().isEmpty() ? "ванильный" : SkinManager.selectedName()), rw, vt, vb);
        y = DeveloperTab.buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{"Открыть папку скинов", "Обновить список", "Сбросить скин"},
                new Runnable[]{SkinsTab::openFolder, SkinsTab::refresh, SkinsTab::reset});
        y = Widgets.input(host, ctx, tr, "skinQuery", "Ник (Steve, Alex, Notch…) или ссылка на PNG", left, y, rw, 22, mouseX, mouseY, vt, vb);
        y = DeveloperTab.btn(host, ctx, tr, busy ? "Загрузка..." : "Найти и надеть", left, y, 150, 22, mouseX, mouseY, vt, vb, SkinsTab::useInput);
        y = DeveloperTab.hint(ctx, tr, left, y, "Статус: " + status, rw, vt, vb);
        y += 6;

        List<SkinManager.CatalogEntry> local = new ArrayList<>(SkinManager.localSkins());
        y = DeveloperTab.header(ctx, tr, left, y, "Свои скины");
        if (local.isEmpty()) {
            y = DeveloperTab.hint(ctx, tr, left, y, "Пока пусто — положи PNG 64×64 в папку скинов и нажми «Обновить список».", rw, vt, vb);
        } else {
            for (SkinManager.CatalogEntry e : local) {
                if (y + 28 > vt && y < vb) {
                    RenderUtil.roundedRect(ctx, left, y, rw, 26, 5, Theme.BG_CARD);
                    ctx.drawText(tr, RenderUtil.trim(tr, e.name(), rw - 180), left + 8, y + 5, Theme.TEXT, false);
                    ctx.drawText(tr, "локальный файл", left + 8, y + 15, Theme.TEXT_MUTED, false);
                    DeveloperTab.btn(host, ctx, tr, "Надеть", left + rw - 80, y + 2, 74, 22, mouseX, mouseY, vt, vb, () -> {
                        if (SkinManager.selectFile(e.file(), "local")) status = "Надет скин: " + e.name();
                        else status = "Не удалось надеть " + e.name() + " (нужен PNG 64×64)";
                    });
                }
                y += 29;
            }
        }
        y += 6;

        y = DeveloperTab.header(ctx, tr, left, y, "Каталог (MC-Heads / Minotar)");
        for (SkinManager.CatalogEntry e : SkinManager.presetCatalog()) {
            if (y + 28 > vt && y < vb) {
                RenderUtil.roundedRect(ctx, left, y, rw, 26, 5, Theme.BG_CARD);
                ctx.drawText(tr, RenderUtil.trim(tr, e.name(), rw - 180), left + 8, y + 7, Theme.TEXT, false);
                ctx.drawText(tr, e.source(), left + 110, y + 7, Theme.TEXT_MUTED, false);
                final String nick = e.nick();
                DeveloperTab.btn(host, ctx, tr, "Надеть", left + rw - 80, y + 2, 74, 22, mouseX, mouseY, vt, vb, () -> useNick(nick));
            }
            y += 29;
        }

        int total = (y - startY) + 14;
        host.setMaxScroll(total - h + 8);
        ctx.disableScissor();
    }

    private static void openFolder() {
        try {
            Files.createDirectories(SkinManager.skinsDir());
            Util.getOperatingSystem().open(SkinManager.skinsDir().toFile());
            status = "Папка скинов открыта. Положи PNG 64×64 и нажми «Обновить список».";
        } catch (Throwable t) {
            status = "Не удалось открыть папку: " + t;
        }
    }

    private static void refresh() {
        status = "Найдено своих скинов: " + SkinManager.localSkins().size();
    }

    private static void reset() {
        SkinManager.clearSelection();
        status = "Скин сброшен — используется ванильный скин игрока";
    }

    private static void useInput() {
        String q = UiInputs.get("skinQuery").trim();
        if (q.isEmpty()) {
            status = "Введи ник или ссылку на PNG";
            return;
        }
        if (q.startsWith("http://") || q.startsWith("https://")) {
            if (busy) return;
            busy = true;
            status = "Скачиваю скин по ссылке...";
            Thread t = new Thread(() -> {
                try {
                    String name = SkinManager.downloadByUrl(q);
                    status = "Скин надет: " + name;
                } catch (Exception e) {
                    status = "Ошибка загрузки: " + e.getMessage();
                } finally {
                    busy = false;
                }
            }, "MukhosranskSkinUrl");
            t.setDaemon(true);
            t.start();
        } else {
            useNick(q);
        }
    }

    private static void useNick(String nick) {
        if (busy) return;
        busy = true;
        status = "Скачиваю скин «" + nick + "»...";
        Thread t = new Thread(() -> {
            try {
                String name = SkinManager.downloadByNick(nick);
                status = "Скин надет: " + nick + " → " + name;
            } catch (Exception e) {
                status = "Не удалось скачать скин «" + nick + "»: " + e.getMessage();
            } finally {
                busy = false;
            }
        }, "MukhosranskSkinNick");
        t.setDaemon(true);
        t.start();
    }
}
