package com.realvisuals.gui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Редактор и запускатель Python-скриптов для управления игрой (боты).
 * Пока открыт админ-режим, мод слушает 127.0.0.1:48721 (BotBridge) — Python шлёт команды по TCP.
 * Кнопка «Выполнить» запускает локальный python (py -3 / python) с переменной окружения MUKHO_BRIDGE.
 */
public final class PythonEditor {
    private PythonEditor() {
    }

    public static final String BOT_EXAMPLE = """
            # Пример бота для «Мухосранск клиент»
            # Мост управления игрой работает при включённом .adminmode: 127.0.0.1:48721
            import socket, time

            def cmd(text):
                with socket.create_connection(("127.0.0.1", 48721), timeout=5) as s:
                    s.sendall((text + "\\n").encode("utf-8"))
                    return s.recv(4096).decode("utf-8", "replace").strip()

            print("ping ->", cmd("ping"))
            print("pos  ->", cmd("pos"))
            cmd("chat Привет от бота!")
            cmd("slot 1")
            cmd("attack down"); time.sleep(0.4); cmd("attack up")
            stop = cmd("stop")
            print("stop ->", stop)
            """;

    private static volatile Process currentProcess;

    public static void open() {
        SwingUtilities.invokeLater(() -> {
            try {
                build();
            } catch (Throwable t) {
                t.printStackTrace();
            }
        });
    }

    private static void build() {
        JFrame frame = new JFrame("Мухосранск — Python-скрипты (боты)");
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.setSize(860, 720);
        frame.setLocationRelativeTo(null);

        JTextArea code = new JTextArea(BOT_EXAMPLE);
        code.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        code.setTabSize(4);

        JTextArea out = new JTextArea();
        out.setEditable(false);
        out.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        JButton run = new JButton("▶ Запустить Python");
        JButton stop = new JButton("■ Остановить");
        JButton clear = new JButton("Очистить вывод");
        JButton copySample = new JButton("Пример бота");
        JLabel status = new JLabel("Мост ботов: 127.0.0.1:48721 (работает только в .adminmode)");

        run.addActionListener(e -> {
            if (currentProcess != null && currentProcess.isAlive()) {
                out.append("[уже запущен другой скрипт — сначала остановите его]\n");
                return;
            }
            try {
                Path tmp = Files.createTempFile("mukhosransk-bot-", ".py");
                Files.writeString(tmp, code.getText(), StandardCharsets.UTF_8);
                String[] pythonCmd = findPython();
                if (pythonCmd == null) {
                    out.append("[ОШИБКА] Python не найден (нужен python или py -3 в PATH).\n");
                    return;
                }
                java.util.List<String> cmd = new java.util.ArrayList<>(java.util.Arrays.asList(pythonCmd));
                cmd.add("-u");
                cmd.add(tmp.toString());
                ProcessBuilder pb = new ProcessBuilder(cmd);
                pb.redirectErrorStream(true);
                pb.environment().put("MUKHO_BRIDGE", "127.0.0.1:48721");
                out.append("$ " + String.join(" ", cmd) + "\n");
                Process p = pb.start();
                currentProcess = p;
                Thread reader = new Thread(() -> {
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            final String l = line;
                            SwingUtilities.invokeLater(() -> out.append(l + "\n"));
                        }
                    } catch (Exception ignored) {
                    }
                    final int exit = p.isAlive() ? -1 : p.exitValue();
                    SwingUtilities.invokeLater(() -> out.append("[скрипт завершён, код " + exit + "]\n"));
                }, "MukhosranskPyOut");
                reader.setDaemon(true);
                reader.start();
            } catch (Throwable t) {
                out.append("[ОШИБКА] " + t + "\n");
            }
        });

        stop.addActionListener(e -> {
            if (currentProcess != null && currentProcess.isAlive()) {
                currentProcess.destroyForcibly();
                out.append("[скрипт остановлен]\n");
            }
        });
        clear.addActionListener(e -> out.setText(""));
        copySample.addActionListener(e -> code.setText(BOT_EXAMPLE));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        buttons.add(run);
        buttons.add(stop);
        buttons.add(clear);
        buttons.add(copySample);
        buttons.add(status);

        JScrollPane codeScroll = new JScrollPane(code);
        JScrollPane outScroll = new JScrollPane(out);
        outScroll.setPreferredSize(new Dimension(820, 180));
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, codeScroll, outScroll);
        split.setResizeWeight(0.7);

        frame.getContentPane().setLayout(new BorderLayout());
        frame.getContentPane().add(buttons, BorderLayout.NORTH);
        frame.getContentPane().add(split, BorderLayout.CENTER);
        // поверх окна Minecraft, чтобы редактор был виден сразу
        frame.setAlwaysOnTop(true);
        frame.setVisible(true);
        frame.toFront();
        frame.requestFocus();
    }

    private static volatile String PY_LABEL = null;

    public static String pythonLabel() {
        if (PY_LABEL == null) {
            String[] p = findPython();
            PY_LABEL = p == null ? "не найден (установи Python 3)" : String.join(" ", p) + " — найден";
        }
        return PY_LABEL;
    }

    private static String[] findPython() {
        String[][] candidates = {{"py", "-3"}, {"python", null}, {"python3", null}};
        for (String[] c : candidates) {
            try {
                java.util.List<String> cmd = new java.util.ArrayList<>();
                cmd.add(c[0]);
                if (c[1] != null) cmd.add(c[1]);
                cmd.add("--version");
                Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
                if (p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS) && p.exitValue() == 0) {
                    return c[1] != null ? new String[]{c[0], c[1]} : new String[]{c[0]};
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }
}
