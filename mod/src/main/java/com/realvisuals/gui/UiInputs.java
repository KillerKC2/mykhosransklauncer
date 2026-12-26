package com.realvisuals.gui;

import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

/** Общие текстовые поля интерфейса (консоль, поиск Modrinth, запрос ИИ, ресурспак и т.д.). */
public final class UiInputs {
    private static final Map<String, StringBuilder> VALUES = new HashMap<>();
    private static final Map<String, Runnable> ON_SUBMIT = new HashMap<>();
    private static String focus = null;

    private UiInputs() {
    }

    public static String get(String id) {
        StringBuilder sb = VALUES.get(id);
        return sb == null ? "" : sb.toString();
    }

    public static void set(String id, String value) {
        StringBuilder sb = VALUES.computeIfAbsent(id, k -> new StringBuilder());
        sb.setLength(0);
        if (value != null) sb.append(value);
    }

    public static void focus(String id) {
        focus = id;
    }

    public static void blur() {
        focus = null;
    }

    public static boolean isFocused(String id) {
        return id != null && id.equals(focus);
    }

    public static boolean anyFocused() {
        return focus != null;
    }

    public static String focusedId() {
        return focus;
    }

    public static void onSubmit(String id, Runnable action) {
        if (action == null) ON_SUBMIT.remove(id);
        else ON_SUBMIT.put(id, action);
    }

    public static boolean handleKey(int keyCode) {
        if (focus == null) return false;
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            blur();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            StringBuilder sb = VALUES.get(focus);
            if (sb != null && sb.length() > 0) sb.deleteCharAt(sb.length() - 1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            Runnable r = ON_SUBMIT.get(focus);
            if (r != null) r.run();
            return true;
        }
        return true;
    }

    public static boolean handleChar(String s) {
        if (focus == null) return false;
        if (s != null && !s.isEmpty() && s.charAt(0) >= 32) {
            StringBuilder sb = VALUES.computeIfAbsent(focus, k -> new StringBuilder());
            if (sb.length() < 400) sb.append(s);
        }
        return true;
    }

    public static String take(String id) {
        String v = get(id).trim();
        set(id, "");
        return v;
    }
}
