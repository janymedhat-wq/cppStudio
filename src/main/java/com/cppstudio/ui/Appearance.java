package com.cppstudio.ui;

import com.formdev.flatlaf.*;
import java.awt.*;
import java.io.IOException;
import java.util.Map;
import java.util.prefs.Preferences;
import javax.swing.*;
import org.fife.ui.rsyntaxtextarea.*;

public final class Appearance {
    private static final Preferences PREFS = Preferences.userRoot().node("cppstudio");

    private static String theme() { return PREFS.get("theme", "Black"); }
    private static String family() { return PREFS.get("font", Font.MONOSPACED); }
    private static int size() { return PREFS.getInt("size", 15); }

    public static void applyUI() {
        boolean black = theme().equals("Black");
        FlatLaf.setGlobalExtraDefaults(black
                ? Map.of("@accentColor", "#2f81f7", "@background", "#000000",
                        "@componentBackground", "#000000", "@menuBackground", "#000000")
                : Map.of("@accentColor", "#2f81f7"));
        if (theme().equals("Light")) FlatLightLaf.setup();
        else FlatDarkLaf.setup();
    }

    static void style(EditorWorkspace.Tab t) {
        String xml = switch (theme()) {
            case "Light" -> "idea";
            case "Monokai" -> "monokai";
            default -> "dark";
        };
        try (var in = RSyntaxTextArea.class.getResourceAsStream(
                "/org/fife/ui/rsyntaxtextarea/themes/" + xml + ".xml")) {
            Theme.load(in).apply(t.area);
        } catch (IOException e) {
            System.err.println("Editor theme not loaded: " + e);
        }
        if (theme().equals("Black")) {
            t.area.setBackground(Color.BLACK);
            t.area.setCurrentLineHighlightColor(new Color(22, 22, 22));
            t.getGutter().setBackground(Color.BLACK);
        }
        Font font = new Font(family(), Font.PLAIN, size());
        t.area.setFont(font);
        t.area.setWrapStyleWord(true);
        t.area.setLineWrap(PREFS.getBoolean("wrap", false));
        t.getGutter().setLineNumberFont(font);
    }

    private static void restyle(EditorWorkspace editors) {
        for (Component c : editors.getComponents())
            if (c instanceof EditorWorkspace.Tab t) style(t);
    }

    private static void setSize(EditorWorkspace editors, int size) {
        PREFS.putInt("size", Math.max(8, Math.min(40, size)));
        restyle(editors);
    }

    static JMenu viewMenu(JFrame owner, EditorWorkspace editors, Action refresh) {
        JMenu view = new JMenu("View");
        view.add(refresh);
        JMenu themes = new JMenu("Theme");
        ButtonGroup group = new ButtonGroup();
        for (String name : new String[]{"Black", "Dark", "Monokai", "Light"}) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(name, name.equals(theme()));
            item.addActionListener(e -> {
                PREFS.put("theme", name);
                applyUI();
                FlatLaf.updateUI();
                restyle(editors);
            });
            group.add(item);
            themes.add(item);
        }
        view.add(themes);
        JCheckBoxMenuItem wrap = new JCheckBoxMenuItem("Word Wrap", PREFS.getBoolean("wrap", false));
        wrap.addActionListener(e -> {
            PREFS.putBoolean("wrap", wrap.isSelected());
            restyle(editors);
        });
        view.add(wrap);
        item(view, "Font...", null, () -> chooseFont(owner, editors));
        item(view, "Bigger Text", "control EQUALS", () -> setSize(editors, size() + 1));
        item(view, "Smaller Text", "control MINUS", () -> setSize(editors, size() - 1));
        return view;
    }

    private static void item(JMenu menu, String name, String key, Runnable body) {
        JMenuItem item = new JMenuItem(name);
        if (key != null) item.setAccelerator(KeyStroke.getKeyStroke(key));
        item.addActionListener(e -> body.run());
        menu.add(item);
    }

    private static void chooseFont(JFrame owner, EditorWorkspace editors) {
        JComboBox<String> fonts = new JComboBox<>(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        fonts.setSelectedItem(family());
        JSpinner size = new JSpinner(new SpinnerNumberModel(size(), 8, 40, 1));
        Object[] form = {"Font", fonts, "Size", size};
        if (JOptionPane.showConfirmDialog(owner, form, "Editor Font",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        PREFS.put("font", (String) fonts.getSelectedItem());
        setSize(editors, (Integer) size.getValue());
    }
}
