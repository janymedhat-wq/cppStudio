package com.cppstudio;

import com.cppstudio.ui.MainWindow;
import com.formdev.flatlaf.*;
import java.util.Map;
import javax.swing.*;

public final class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            FlatLaf.setGlobalExtraDefaults(Map.of(
                    "@accentColor", "#2f81f7",
                    "@background", "#000000",
                    "@componentBackground", "#000000",
                    "@menuBackground", "#000000"));
            FlatDarkLaf.setup();
            new MainWindow().setVisible(true);
        });
    }
}
