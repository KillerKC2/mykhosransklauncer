package com.realvisuals.gui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JEditorPane;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.HyperlinkEvent;
import javax.swing.text.html.HTMLDocument;
import javax.swing.text.html.HTMLEditorKit;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Браузер «прямо в игре» (отдельное HTML-окно поверх Minecraft, открывается из меню/админ-режима).
 * Рендер HTML — средствами Swing (JEditorPane): базовые страницы, ссылки, переходы, назад/вперёд.
 */
public final class InGameBrowser {
    private InGameBrowser() {
    }

    private static final String HOME_HTML = """
            <html><head><title>Мухосранск — браузер</title></head><body style="background:#0d0d14;color:#e8e8f5;font-family:sans-serif">
            <h2 style="color:#22e6ff">Браузер «Мухосранск»</h2>
            <p>Введите адрес в строке сверху и нажмите «Перейти» или Enter.</p>
            <ul>
            <li><b>Modrinth</b> — моды, ресурспаки, шейдеры для Minecraft</li>
            <li><b>Fabric Wiki</b> — документация по Fabric API</li>
            </ul>
            <p>Важно: это облегчённый HTML-браузер (Swing JEditorPane), а не Chromium — современные JS-сайты могут отображаться не полностью.</p>
            </body></html>
            """;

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
        JFrame frame = new JFrame("Мухосранск — браузер");
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.setSize(980, 720);
        frame.setLocationRelativeTo(null);

        JPanel top = new JPanel(new BorderLayout(6, 6));
        top.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        JPanel nav = new JPanel(new BorderLayout(4, 0));

        JButton back = new JButton("◀");
        JButton fwd = new JButton("▶");
        JButton reload = new JButton("⟳");
        JButton home = new JButton("Домой");
        JTextField urlField = new JTextField("https://modrinth.com/");
        JButton go = new JButton("Перейти");

        JPanel left = new JPanel();
        left.add(back);
        left.add(fwd);
        left.add(reload);
        left.add(home);
        nav.add(left, BorderLayout.WEST);
        nav.add(urlField, BorderLayout.CENTER);
        nav.add(go, BorderLayout.EAST);
        top.add(nav, BorderLayout.CENTER);

        JEditorPane pane = new JEditorPane();
        pane.setEditable(false);
        pane.setContentType("text/html");
        pane.setEditorKit(new HTMLEditorKit());
        pane.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        pane.setText(HOME_HTML);

        java.util.ArrayDeque<String> history = new java.util.ArrayDeque<>();
        java.util.concurrent.atomic.AtomicReference<String> current = new java.util.concurrent.atomic.AtomicReference<>("about:home");

        java.util.function.BiConsumer<String, Boolean> navigate = new java.util.function.BiConsumer<>() {
            @Override
            public void accept(String raw, Boolean push) {
                String u = raw.trim();
                if (u.isEmpty() || u.equalsIgnoreCase("about:home")) {
                    pane.setText(HOME_HTML);
                    urlField.setText("");
                    current.set("about:home");
                    return;
                }
                if (!u.contains("://")) u = "https://" + u;
                final String target = u;
                urlField.setText(target);
                new Thread(() -> {
                    try {
                        URL url = new URL(target);
                        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                        conn.setConnectTimeout(8000);
                        conn.setReadTimeout(12000);
                        conn.setInstanceFollowRedirects(true);
                        conn.setRequestProperty("User-Agent", "Mozilla/5.0 MukhosranskClient/2.0");
                        int code = conn.getResponseCode();
                        java.io.InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
                        String html = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
                        conn.disconnect();
                        SwingUtilities.invokeLater(() -> {
                            try {
                                HTMLDocument doc = (HTMLDocument) pane.getDocument();
                                doc.setBase(url);
                                pane.setText(html.isEmpty() ? "<html><body>Пустой ответ " + code + "</body></html>" : html);
                                pane.setCaretPosition(0);
                                if (push) {
                                    history.push(current.get());
                                    current.set(target);
                                }
                            } catch (Throwable ignored) {
                            }
                        });
                    } catch (Throwable ex) {
                        SwingUtilities.invokeLater(() -> pane.setText(
                                "<html><body style='background:#0d0d14;color:#f87171'><h3>Не удалось открыть страницу</h3><pre>"
                                        + escape(String.valueOf(ex)) + "</pre></body></html>"));
                    }
                }, "MukhosranskBrowser").start();
            }
        };

        java.util.function.Consumer<String> load = s -> navigate.accept(s, true);

        go.addActionListener(e -> load.accept(urlField.getText()));
        urlField.addActionListener(e -> load.accept(urlField.getText()));
        home.addActionListener(e -> load.accept("about:home"));
        reload.addActionListener(e -> load.accept(current.get()));
        back.addActionListener(e -> {
            if (history.isEmpty()) return;
            String prev = history.pop();
            current.set(prev);
            navigate.accept(prev, false);
        });
        fwd.addActionListener(e -> {
            // упрощённо: вперёд не храним отдельный стек, просто перезагружаем текущую
            load.accept(current.get());
        });
        pane.addHyperlinkListener(e -> {
            if (e.getEventType() == HyperlinkEvent.EventType.ACTIVATED && e.getURL() != null) {
                load.accept(e.getURL().toString());
            }
        });

        frame.getContentPane().add(top, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(pane);
        scroll.setPreferredSize(new Dimension(960, 640));
        frame.getContentPane().add(scroll, BorderLayout.CENTER);
        // поверх окна Minecraft (иначе окно открывается «позади» игры и кажется, что браузер не работает)
        frame.setAlwaysOnTop(true);
        frame.setVisible(true);
        frame.toFront();
        frame.requestFocus();
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
