package com.realvisuals.core;

import java.util.HashMap;
import java.util.Map;

/** Простая локализация интерфейса: ru (исходные строки) / en (словарь). */
public final class Lang {
    private static final Map<String, String> EN = new HashMap<>();

    static {
        EN.put("Читы", "Cheats");
        EN.put("Настройки", "Settings");
        EN.put("Игры", "Games");
        EN.put("Ресурсы", "Resources");
        EN.put("Разработка", "Developer");
        EN.put("Стример", "Streamer");
        EN.put("HUD-редактор", "HUD editor");
        EN.put("Поиск...", "Search...");
        EN.put("RIGHT SHIFT — открыть/закрыть меню   •   ESC — закрыть", "RIGHT SHIFT — toggle menu   •   ESC — close");
        EN.put("Меню", "Menu");
        EN.put("Внешний вид меню", "Menu appearance");
        EN.put("Размер меню", "Menu scale");
        EN.put("Тема интерфейса", "Interface theme");
        EN.put("Анимации интерфейса", "Interface animations");
        EN.put("Консоль в меню", "Console in menu");
        EN.put("Язык", "Language");
        EN.put("Язык: Русский", "Language: English");
        EN.put("Профили конфигов", "Config profiles");
        EN.put("Сохранить профиль…", "Save profile…");
        EN.put("Загрузить", "Load");
        EN.put("Удалить", "Delete");
        EN.put("Консоль", "Console");
        EN.put("Введи команду и нажми Enter", "Type a command and press Enter");
        EN.put("неизвестная команда", "unknown command");
        EN.put("ИИ-помощник (конфиг)", "AI assistant (config)");
        EN.put("Настройки ИИ (токен, модель, URL)", "AI settings (token, model, URL)");
        EN.put("Спросить ИИ", "Ask AI");
        EN.put("Применить действия", "Apply actions");
        EN.put("Опиши, какой конфиг собрать…", "Describe the config to build…");
        EN.put("Кликер", "Clicker");
        EN.put("КЛИК!", "CLICK!");
        EN.put("Рулетка", "Roulette");
        EN.put("КРАСНОЕ x2", "RED x2");
        EN.put("ЧЁРНОЕ x2", "BLACK x2");
        EN.put("ЗЕРО x14", "ZERO x14");
        EN.put("КРУТИТЬ", "SPIN");
        EN.put("Ресурспаки и шейдеры (Modrinth)", "Resource packs & shaders (Modrinth)");
        EN.put("Ресурспаки", "Resource packs");
        EN.put("Шейдеры", "Shaders");
        EN.put("Найти", "Search");
        EN.put("Скачать", "Download");
        EN.put("Свой ресурспак", "Custom resource pack");
        EN.put("Создать ресурспак", "Create resource pack");
        EN.put("Python-среда", "Python environment");
        EN.put("Открыть редактор Python (боты)", "Open Python editor (bots)");
        EN.put("Скопировать пример бота", "Copy bot example");
        EN.put("Чат: скрыт", "Chat: hidden");
        EN.put("Скрыть чат", "Hide chat");
        EN.put("Чат и команды скрыты (стрим-режим)", "Chat and commands hidden (stream mode)");
        EN.put("Запись экрана", "Screen recording");
        EN.put("Начать запись экрана", "Start screen recording");
        EN.put("Остановить запись", "Stop recording");
        EN.put("Кот-стример (реагирует на клавиши и мышь)", "Stream cat (reacts to keys & mouse)");
        EN.put("Паника-режим (проверка на читы)", "Panic mode (cheat check)");
        EN.put("Режим стримера", "Streamer mode");
        EN.put("Обновления", "Updates");
        EN.put("Обновить список", "Refresh list");
    }

    private Lang() {
    }

    public static String t(String ru) {
        if (ru == null) return "";
        if ("en".equalsIgnoreCase(AdminConfig.language)) {
            return EN.getOrDefault(ru, ru);
        }
        return ru;
    }

    public static void toggle() {
        AdminConfig.language = "en".equalsIgnoreCase(AdminConfig.language) ? "ru" : "en";
    }
}
