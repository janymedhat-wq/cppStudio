package com.cppstudio.ui;

import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import javax.swing.*;

final class NewFileDialog {
    private static final String[][] TYPES = {
        {"C++ program (main)", "main.cpp", "#include <iostream>\n\nint main() {\n    return 0;\n}\n"},
        {"C++ source file", "source.cpp", ""},
        {"Header file", "header.h", "#pragma once\n\n"},
        {"Class (in a header)", "MyClass.h", "#pragma once\n\nclass $NAME {\npublic:\n    $NAME() = default;\n\nprivate:\n};\n"},
        {"Struct (in a header)", "Data.h", "#pragma once\n\nstruct $NAME {\n};\n"},
        {"C source file", "program.c", "#include <stdio.h>\n\nint main(void) {\n    return 0;\n}\n"},
        {"Resource file", "app.rc", "1 VERSIONINFO\nFILEVERSION 1,0,0,0\nBEGIN\nEND\n"},
        {"CMake file", "CMakeLists.txt", "cmake_minimum_required(VERSION 3.16)\nproject(app CXX)\nadd_executable(app main.cpp)\n"},
        {"Text file", "notes.txt", ""}
    };

    /** Creates the chosen file and returns it, or null if cancelled. */
    static Path ask(Component owner, File folder) {
        JList<String> list = new JList<>(java.util.Arrays.stream(TYPES).map(t -> t[0]).toArray(String[]::new));
        list.setVisibleRowCount(TYPES.length);
        JTextField name = new JTextField(TYPES[0][1], 28);
        JTextField place = new JTextField(folder != null ? folder.getAbsolutePath()
                : System.getProperty("user.home"));
        list.setSelectedIndex(0);
        list.addListSelectionListener(e -> {
            if (list.getSelectedIndex() >= 0) name.setText(TYPES[list.getSelectedIndex()][1]);
        });
        Object[] form = {"Type", new JScrollPane(list), "File name", name, "Folder", place};
        while (JOptionPane.showConfirmDialog(owner, form, "New File", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            try {
                String n = name.getText().trim();
                if (n.isEmpty() || n.contains("/") || n.contains("\\")) throw new IOException("Enter a file name.");
                Path dir = Path.of(place.getText().trim()).toAbsolutePath();
                if (!Files.isDirectory(dir)) throw new IOException("That folder does not exist.");
                Path file = dir.resolve(n);
                String base = n.replaceFirst("\\..*$", "").replaceAll("\\W", "_");
                String text = TYPES[Math.max(0, list.getSelectedIndex())][2].replace("$NAME", base);
                Files.writeString(file, text, StandardOpenOption.CREATE_NEW);
                return file;
            } catch (FileAlreadyExistsException ex) {
                JOptionPane.showMessageDialog(owner, "That file already exists.");
            } catch (IOException | InvalidPathException ex) {
                JOptionPane.showMessageDialog(owner, ex.getMessage());
            }
        }
        return null;
    }
}
