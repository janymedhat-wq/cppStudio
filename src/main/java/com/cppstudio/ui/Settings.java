package com.cppstudio.ui;

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.prefs.Preferences;
import java.util.regex.Pattern;
import javax.swing.*;

final class Settings {
    static final Preferences PREFS = Preferences.userRoot().node("cppstudio");
    private static final Pattern FLAG = Pattern.compile("(?:[^\\s\"]|\"[^\"]*\")+");

    static List<String> command() {
        List<String> cmd = new ArrayList<>(List.of(PREFS.get("compiler", "g++"),
                "-std=" + PREFS.get("standard", "c++17"), "-Wall", "-Wextra"));
        if (PREFS.get("mode", "Debug").equals("Release")) cmd.add("-O2");
        else { cmd.add("-g"); cmd.add("-O0"); }
        cmd.addAll(split(PREFS.get("flags", "")));
        return cmd;
    }

    static List<String> linkerFlags() { return split(PREFS.get("linker", "")); }

    private static List<String> split(String text) {
        return FLAG.matcher(text).results().map(m -> m.group().replace("\"", "")).toList();
    }

    static void show(Component owner) {
        JTextField compiler = new JTextField(PREFS.get("compiler", "g++"), 28);
        JButton browse = new JButton("Browse...");
        browse.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            if (fc.showOpenDialog(owner) == JFileChooser.APPROVE_OPTION)
                compiler.setText(fc.getSelectedFile().getAbsolutePath());
        });
        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.add(compiler);
        row.add(browse, BorderLayout.EAST);
        JComboBox<String> standard = new JComboBox<>(new String[]{"c++17", "c++20", "c++23", "gnu++17", "gnu++20", "gnu++23"});
        standard.setSelectedItem(PREFS.get("standard", "c++17"));
        JComboBox<String> mode = new JComboBox<>(new String[]{"Debug", "Release"});
        mode.setSelectedItem(PREFS.get("mode", "Debug"));
        JTextField flags = new JTextField(PREFS.get("flags", ""));
        JTextField linker = new JTextField(PREFS.get("linker", ""));
        JCheckBox restore = new JCheckBox("Reopen last session on startup",
                PREFS.getBoolean("restore", true));
        Object[] form = {"Compiler (g++ or clang++)", row, "C++ standard", standard, "Build mode", mode,
                "Extra compiler flags", flags, "Linker flags (e.g. -static)", linker, restore};
        if (JOptionPane.showConfirmDialog(owner, form, "Settings", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        PREFS.put("compiler", compiler.getText().isBlank() ? "g++" : compiler.getText().trim());
        PREFS.put("standard", (String) standard.getSelectedItem());
        PREFS.put("mode", (String) mode.getSelectedItem());
        PREFS.put("flags", flags.getText().trim());
        PREFS.put("linker", linker.getText().trim());
        PREFS.putBoolean("restore", restore.isSelected());
    }
}
