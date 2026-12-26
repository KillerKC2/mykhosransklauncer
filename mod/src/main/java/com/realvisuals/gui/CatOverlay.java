package com.realvisuals.gui;

import com.realvisuals.core.AdminConfig;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.geom.Path2D;

/** Кот-стример поверх игры: сидит за клавиатурой/мышкой и «нажимает» лапой, когда ты жмёшь клавиши/мышь. */
public final class CatOverlay {
    private static JFrame frame;
    private static volatile long lastKey = 0;
    private static volatile long lastMouse = 0;

    private CatOverlay() {
    }

    public static void show() {
        SwingUtilities.invokeLater(() -> {
            if (frame != null) {
                frame.setVisible(true);
                frame.toFront();
                return;
            }
            try {
                build();
            } catch (Throwable ignored) {
            }
        });
    }

    public static void hide() {
        SwingUtilities.invokeLater(() -> {
            if (frame != null) {
                frame.dispose();
                frame = null;
            }
        });
    }

    public static void onKey() {
        lastKey = System.currentTimeMillis();
    }

    public static void onMouse() {
        lastMouse = System.currentTimeMillis();
    }

    private static void build() {
        JFrame f = new JFrame("Cat");
        f.setUndecorated(true);
        f.setAlwaysOnTop(true);
        f.setSize(250, 160);
        try {
            Dimension sc = Toolkit.getDefaultToolkit().getScreenSize();
            f.setLocation(sc.width - 262, sc.height - 200);
        } catch (Throwable ignored) {
        }
        JPanel panel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g0) {
                super.paintComponent(g0);
                Graphics2D g = (Graphics2D) g0;
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                long now = System.currentTimeMillis();
                float kd = Math.max(0f, 1f - (now - lastKey) / 180f);
                float md = Math.max(0f, 1f - (now - lastMouse) / 220f);
                g.setColor(new Color(18, 18, 30, 235));
                g.fillRoundRect(0, 0, 250, 160, 18, 18);
                g.setColor(new Color(34, 230, 255, 180));
                g.drawRoundRect(0, 0, 249, 159, 18, 18);
                g.setColor(new Color(50, 52, 74));
                g.fillRoundRect(12, 104, 226, 44, 10, 10);
                g.setColor(new Color(245, 165, 70));
                g.fillOval(85, 42, 80, 64);
                g.fillOval(100, 16, 52, 46);
                Path2D earL = new Path2D.Double();
                earL.moveTo(104, 26);
                earL.lineTo(106, 4);
                earL.lineTo(120, 20);
                earL.closePath();
                g.fill(earL);
                Path2D earR = new Path2D.Double();
                earR.moveTo(148, 26);
                earR.lineTo(146, 4);
                earR.lineTo(132, 20);
                earR.closePath();
                g.fill(earR);
                g.setColor(new Color(30, 26, 26));
                g.fillOval(114, 32, 6, 8);
                g.fillOval(132, 32, 6, 8);
                g.setColor(new Color(255, 150, 160));
                g.fillOval(123, 42, 6, 5);
                // клавиатура
                g.setColor(new Color(30, 32, 46));
                g.fillRoundRect(16, 118, 110, 22, 6, 6);
                g.setColor(new Color(90, 96, 130));
                for (int i = 0; i < 8; i++) g.fillRoundRect(20 + i * 13, 122, 10, 6, 2, 2);
                for (int i = 0; i < 7; i++) g.fillRoundRect(26 + i * 13, 131, 10, 5, 2, 2);
                // лапа на клавиатуре
                g.setColor(new Color(250, 190, 100));
                g.fillOval(96, 118 + (int) (10 * kd), 26, 16);
                // мышка
                g.setColor(new Color(30, 32, 46));
                g.fillRoundRect(170, 124, 26, 30, 12, 12);
                g.setColor(new Color(90, 96, 130));
                g.drawLine(183, 126, 183, 136);
                g.setColor(new Color(250, 190, 100));
                g.fillOval(170, 118 + (int) (8 * md), 24, 16);
                // индикатор
                g.setColor(new Color(34, 230, 255));
                g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
                g.drawString(kd > 0.05f ? "клавиша" : (md > 0.05f ? "клик" : "кот на стриме"), 150, 18);
                g.dispose();
            }
        };
        panel.setOpaque(false);
        f.setContentPane(panel);
        frame = f;
        f.setVisible(true);
        f.toFront();
        Timer timer = new Timer(45, e -> {
            if (!AdminConfig.catOverlay) {
                hide();
                return;
            }
            panel.repaint();
        });
        timer.setRepeats(true);
        timer.start();
    }
}
