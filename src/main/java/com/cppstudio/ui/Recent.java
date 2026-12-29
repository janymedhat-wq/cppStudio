package com.cppstudio.ui;

import java.io.File;
import java.util.*;
import java.util.function.Consumer;
import javax.swing.*;

final class Recent {
    private static List<String> list() {
        List<String> all = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            String s = Settings.PREFS.get("recent" + i, "");
            if (!s.isEmpty()) all.add(s);
        }
        return all;
    }

    static void add(File folder) {
        List<String> all = list();
        all.remove(folder.getAbsolutePath());
        all.add(0, folder.getAbsolutePath());
        for (int i = 0; i < 8; i++) Settings.PREFS.put("recent" + i, i < all.size() ? all.get(i) : "");
    }

    static void fill(JMenu menu, Consumer<File> open) {
        menu.removeAll();
        for (String path : list()) {
            File folder = new File(path);
            JMenuItem item = menu.add(path);
            item.setEnabled(folder.isDirectory());
            item.addActionListener(e -> open.accept(folder));
        }
        if (menu.getItemCount() == 0) menu.add("(none yet)").setEnabled(false);
    }
}
