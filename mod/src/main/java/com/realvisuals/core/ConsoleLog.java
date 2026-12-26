package com.realvisuals.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Общий лог для внутриигровой консоли меню (команды и ответы клиента). */
public final class ConsoleLog {
    private static final int MAX = 120;
    private static final Deque<String> LINES = new ArrayDeque<>();

    private ConsoleLog() {
    }

    public static synchronized void add(String line) {
        if (line == null) return;
        String clean = line.replaceAll("§.", "").trim();
        if (clean.isEmpty()) return;
        LINES.addLast(clean);
        while (LINES.size() > MAX) LINES.removeFirst();
    }

    public static synchronized List<String> snapshot() {
        return new ArrayList<>(LINES);
    }
}
