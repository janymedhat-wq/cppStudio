package com.cppstudio.ui;

import java.awt.*;
import javax.swing.*;

final class Icons implements Icon {
    private final String name;

    private Icons(String name) { this.name = name; }

    static void apply(JToolBar bar) {
        for (Component c : bar.getComponents())
            if (c instanceof AbstractButton b && b.getAction() != null) {
                String name = (String) b.getAction().getValue(Action.NAME);
                b.setHideActionText(true);
                b.setIcon(new Icons(name));
                b.setToolTipText(name);
            }
    }

    public int getIconWidth() { return 20; }
    public int getIconHeight() { return 20; }

    public void paintIcon(Component c, Graphics g0, int x, int y) {
        Graphics2D g = (Graphics2D) g0.create();
        g.translate(x, y);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(!c.isEnabled() ? Color.GRAY : switch (name) {
            case "Run" -> new Color(63, 185, 80);
            case "Stop" -> new Color(248, 81, 73);
            case "Build" -> new Color(210, 153, 34);
            default -> c.getForeground();
        });
        switch (name) {
            case "New", "New Project" -> {
                g.drawPolygon(new int[]{4, 11, 16, 16, 4}, new int[]{2, 2, 7, 18, 18}, 5);
                if (name.equals("New Project")) { g.drawLine(7, 12, 13, 12); g.drawLine(10, 9, 10, 15); }
            }
            case "Open File", "Open Folder" -> {
                g.drawPolygon(new int[]{2, 8, 10, 18, 18, 2}, new int[]{4, 4, 6, 6, 16, 16}, 6);
                if (name.equals("Open File")) g.drawLine(6, 11, 14, 11);
            }
            case "Save", "Save All" -> {
                g.drawRect(3, 3, 14, 14);
                g.drawRect(6, 11, 8, 6);
                g.drawLine(7, 6, 12, 6);
                if (name.equals("Save All")) g.drawLine(1, 1, 14, 1);
            }
            case "Undo", "Redo" -> {
                if (name.equals("Redo")) { g.translate(20, 0); g.scale(-1, 1); }
                g.drawArc(3, 6, 14, 12, 0, 160);
                g.drawPolyline(new int[]{3, 4, 9}, new int[]{5, 10, 9}, 3);
            }
            case "Run" -> g.fillPolygon(new int[]{5, 17, 5}, new int[]{3, 10, 17}, 3);
            case "Stop" -> g.fillRect(5, 5, 11, 11);
            default -> {
                g.fillPolygon(new int[]{7, 13, 17, 11}, new int[]{4, 1, 6, 10}, 4);
                g.drawLine(10, 8, 3, 17);
            }
        }
        g.dispose();
    }
}
