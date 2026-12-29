package com.cppstudio.ui;

import java.awt.*;
import java.io.File;
import java.nio.file.*;
import javax.swing.*;

final class Session {
    static void save(JFrame window, EditorWorkspace editors, File folder) {
        var p = Settings.PREFS;
        p.put("folder", folder == null ? "" : folder.getAbsolutePath());
        int n = 0;
        for (Component c : editors.getComponents())
            if (c instanceof EditorWorkspace.Tab t && t.path != null)
                p.put("file" + n++, t.path.toString());
        p.putInt("files", n);
        var current = editors.current();
        p.put("active", current == null || current.path == null ? "" : current.path.toString());
        boolean max = (window.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0;
        p.putBoolean("max", max);
        if (!max) {
            p.putInt("width", window.getWidth());
            p.putInt("height", window.getHeight());
        }
    }

    /** Restores window and tabs, and returns the last folder or null. */
    static File restore(JFrame window, EditorWorkspace editors) {
        var p = Settings.PREFS;
        if (!p.getBoolean("restore", true)) return null;
        window.setSize(p.getInt("width", 1280), p.getInt("height", 780));
        window.setLocationRelativeTo(null);
        if (p.getBoolean("max", false)) window.setExtendedState(Frame.MAXIMIZED_BOTH);
        var starter = editors.current();
        boolean opened = false;
        for (int i = 0; i < p.getInt("files", 0); i++) {
            Path file = Path.of(p.get("file" + i, ""));
            if (Files.isRegularFile(file)) { editors.open(file); opened = true; }
        }
        if (opened) {
            editors.remove(starter);
            String active = p.get("active", "");
            if (!active.isEmpty() && Files.isRegularFile(Path.of(active))) editors.open(Path.of(active));
        }
        File folder = new File(p.get("folder", ""));
        return folder.isDirectory() ? folder : null;
    }
}
