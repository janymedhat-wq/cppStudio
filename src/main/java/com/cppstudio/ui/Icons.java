package com.cppstudio.ui;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.stream.Stream;
import javax.swing.*;

final class Icons implements Icon {
    private static final Color PAPER = new Color(232, 236, 242), BLUE = new Color(64, 146, 255),
            YELLOW = new Color(245, 190, 66), GREEN = new Color(62, 201, 96),
            RED = new Color(244, 82, 82), DARK = new Color(24, 30, 42);
    private final String name;

    private Icons(String name) { this.name = name; }

    static void apply(JToolBar bar) {
        for (Component c : bar.getComponents())
            if (c instanceof AbstractButton b && b.getAction() != null) {
                String name = (String) b.getAction().getValue(Action.NAME);
                b.setHideActionText(true);
                b.setIcon(new Icons(name));
                b.setToolTipText(name);
                b.setMargin(new Insets(5, 6, 5, 6));
            }
    }

    static List<Image> appImages() {
        return Stream.of(16, 32, 48, 64, 128, 256).<Image>map(size -> {
            BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = smooth(img.createGraphics());
            g.scale(size / 64.0, size / 64.0);
            g.setColor(DARK);
            g.fillRoundRect(2, 2, 60, 60, 16, 16);
            g.setStroke(new BasicStroke(6, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(BLUE);
            g.drawPolyline(new int[]{21, 10, 21}, new int[]{19, 32, 45}, 3);
            g.drawPolyline(new int[]{43, 54, 43}, new int[]{19, 32, 45}, 3);
            g.setColor(GREEN);
            g.fillPolygon(new int[]{26, 42, 26}, new int[]{22, 32, 42}, 3);
            g.dispose();
            return img;
        }).toList();
    }

    private static Graphics2D smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g;
    }

    public int getIconWidth() { return 22; }
    public int getIconHeight() { return 22; }

    public void paintIcon(Component c, Graphics g0, int x, int y) {
        Graphics2D g = smooth((Graphics2D) g0.create());
        g.translate(x, y);
        if (!c.isEnabled()) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.3f));
        g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (name) {
            case "New", "New Project" -> {
                g.setColor(PAPER);
                g.fillPolygon(new int[]{4, 13, 18, 18, 4}, new int[]{2, 2, 7, 20, 20}, 5);
                g.setColor(BLUE);
                g.fillPolygon(new int[]{13, 18, 13}, new int[]{2, 7, 7}, 3);
                if (name.equals("New Project")) {
                    g.setColor(GREEN);
                    g.fillOval(10, 10, 12, 12);
                    g.setColor(Color.WHITE);
                    g.drawLine(13, 16, 19, 16);
                    g.drawLine(16, 13, 16, 19);
                }
            }
            case "Open File", "Open Folder" -> {
                g.setColor(YELLOW.darker());
                g.fillRoundRect(2, 4, 10, 6, 3, 3);
                g.fillRoundRect(2, 6, 18, 13, 3, 3);
                g.setColor(YELLOW);
                g.fillRoundRect(2, 9, 18, 10, 3, 3);
                if (name.equals("Open File")) {
                    g.setColor(PAPER);
                    g.fillRect(7, 11, 8, 6);
                }
            }
            case "Save", "Save All" -> {
                int o = name.equals("Save All") ? 3 : 0;
                if (o > 0) {
                    g.setColor(BLUE.darker());
                    g.fillRoundRect(6, 1, 15, 15, 3, 3);
                }
                g.setColor(BLUE);
                g.fillRoundRect(2, 2 + o, 18 - o, 18 - o, 3, 3);
                g.setColor(PAPER);
                g.fillRect(5, 3 + o, 12 - o, 5);
                g.fillRect(5, 12 + o / 2, 12 - o, 8 - o / 2);
            }
            case "Undo", "Redo" -> {
                if (name.equals("Redo")) { g.translate(22, 0); g.scale(-1, 1); }
                g.setColor(BLUE);
                g.draw(new Arc2D.Double(4, 7, 14, 12, -20, 180, Arc2D.OPEN));
                g.fillPolygon(new int[]{2, 11, 4}, new int[]{7, 11, 15}, 3);
            }
            case "Run" -> {
                g.setColor(GREEN);
                g.fillPolygon(new int[]{5, 19, 5}, new int[]{3, 11, 19}, 3);
            }
            case "Stop" -> {
                g.setColor(RED);
                g.fillRoundRect(4, 4, 14, 14, 4, 4);
            }
            default -> {
                g.setColor(YELLOW);
                for (int i = 0; i < 8; i++)
                    g.fill(AffineTransform.getRotateInstance(i * Math.PI / 4, 11, 11)
                            .createTransformedShape(new RoundRectangle2D.Double(9, 1, 4, 6, 2, 2)));
                Area ring = new Area(new Ellipse2D.Double(4, 4, 14, 14));
                ring.subtract(new Area(new Ellipse2D.Double(8, 8, 6, 6)));
                g.fill(ring);
            }
        }
        g.dispose();
    }
}
