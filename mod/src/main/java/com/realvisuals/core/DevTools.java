package com.realvisuals.core;

import com.realvisuals.gui.InGameBrowser;
import com.realvisuals.gui.PythonEditor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Util;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/** Запуск разработческих инструментов из меню (всё из Swing-потока). */
public final class DevTools {
    private DevTools() {
    }

    public static void openBrowser() {
        try {
            SwingUtilities.invokeLater(() -> {
                try {
                    InGameBrowser.open();
                } catch (Throwable t) {
                    ClientCommands.msg("Ошибка браузера: " + t);
                }
            });
        } catch (Throwable t) {
            ClientCommands.msg("Ошибка браузера: " + t);
        }
    }

    public static void openPythonEditor() {
        try {
            SwingUtilities.invokeLater(() -> {
                try {
                    PythonEditor.open();
                } catch (Throwable t) {
                    ClientCommands.msg("Ошибка редактора Python: " + t);
                }
            });
        } catch (Throwable t) {
            ClientCommands.msg("Ошибка редактора Python: " + t);
        }
    }

    public static void openModuleFolder() {
        Util.getOperatingSystem().open(ConfigManager.modulesDir().toFile());
    }

    public static void openModsFolder() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null) {
            Util.getOperatingSystem().open(mc.runDirectory.toPath().resolve("mods").toFile());
        }
    }

    public static void editDescription() {
        SwingUtilities.invokeLater(() -> {
            String cur = AdminConfig.description;
            Object res = JOptionPane.showInputDialog(null,
                    "Описание клиента (показывается в главном меню):",
                    "Мухосранск клиент", JOptionPane.PLAIN_MESSAGE, null, null, cur);
            if (res != null) {
                AdminConfig.description = res.toString().trim();
                ConfigManager.save();
            }
        });
    }

    public static void copyBotExample() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.keyboard != null) {
            mc.keyboard.setClipboard(PythonEditor.BOT_EXAMPLE);
            ClientCommands.msg("Пример Python-бота скопирован в буфер обмена.");
        }
    }

    public static void openAccounts() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;
        if (!IasIntegration.openAccounts(mc.currentScreen)) {
            ClientCommands.msg("In-Game Account Switcher (IAS) не найден в mods.");
        }
    }
}
