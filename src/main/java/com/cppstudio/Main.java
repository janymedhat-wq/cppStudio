package com.cppstudio;

import com.cppstudio.ui.Appearance;
import com.cppstudio.ui.MainWindow;
import javax.swing.SwingUtilities;

public final class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Appearance.applyUI();
            new MainWindow().setVisible(true);
        });
    }
}
