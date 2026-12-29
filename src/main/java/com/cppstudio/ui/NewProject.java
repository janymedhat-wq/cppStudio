package com.cppstudio.ui;

import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import javax.swing.*;

final class NewProject {
    private static final String HELLO = """
            #include <iostream>

            int main() {
                std::cout << "Hello from CppStudio!\\n";
                return 0;
            }
            """;

    /** Returns the new project folder, or null if cancelled. */
    static Path ask(Component owner) {
        JTextField name = new JTextField("MyCppProject", 24);
        JTextField place = new JTextField(System.getProperty("user.home"), 24);
        JComboBox<String> type = new JComboBox<>(new String[]{
                "Console application", "Empty project", "Multi-file project", "CMake console application"});
        Extras.templates().forEach(type::addItem);
        JButton browse = new JButton("Browse...");
        browse.addActionListener(e -> {
            JFileChooser fc = new JFileChooser(new File(place.getText()));
            fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            if (fc.showOpenDialog(owner) == JFileChooser.APPROVE_OPTION)
                place.setText(fc.getSelectedFile().getPath());
        });
        JPanel where = new JPanel(new BorderLayout(6, 0));
        where.add(place);
        where.add(browse, BorderLayout.EAST);
        JPanel form = new JPanel(new GridLayout(0, 1, 4, 4));
        for (JComponent c : new JComponent[]{new JLabel("Project name"), name,
                new JLabel("Location"), where, new JLabel("Template"), type}) form.add(c);

        while (JOptionPane.showConfirmDialog(owner, form, "New Project",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            String n = name.getText().trim();
            try {
                if (!n.matches("[A-Za-z0-9_-][A-Za-z0-9 _-]*"))
                    throw new IOException("Use letters, numbers, spaces, - or _ in the name.");
                Path parent = Path.of(place.getText().trim());
                if (!Files.isDirectory(parent)) throw new IOException("That location does not exist.");
                Path dir = parent.resolve(n).toAbsolutePath().normalize();
                if (Files.exists(dir)) throw new IOException("A file or folder with that name already exists.");
                Files.createDirectory(dir);
                if (type.getSelectedIndex() >= 4)
                    Extras.copy(Extras.TEMPLATES.resolve((String) type.getSelectedItem()), dir);
                else create(dir, n, type.getSelectedIndex());
                return dir;
            } catch (IOException | InvalidPathException ex) {
                JOptionPane.showMessageDialog(owner, ex.getMessage(), "Cannot create project",
                        JOptionPane.ERROR_MESSAGE);
            }
        }
        return null;
    }

    private static void create(Path dir, String name, int type) throws IOException {
        Files.writeString(dir.resolve("README.md"), "# " + name + "\n");
        if (type == 1) return;
        Path src = Files.createDirectory(dir.resolve("src"));
        if (type != 2) Files.writeString(src.resolve("main.cpp"), HELLO);
        if (type == 2) {
            Path include = Files.createDirectory(dir.resolve("include"));
            Files.writeString(include.resolve("utils.h"), "#pragma once\n\nint add(int a, int b);\n");
            Files.writeString(src.resolve("utils.cpp"),
                    "#include \"utils.h\"\n\nint add(int a, int b) {\n    return a + b;\n}\n");
            Files.writeString(src.resolve("main.cpp"),
                    "#include <iostream>\n#include \"utils.h\"\n\nint main() {\n"
                    + "    std::cout << add(2, 3) << '\\n';\n    return 0;\n}\n");
        }
        if (type == 3)
            Files.writeString(dir.resolve("CMakeLists.txt"),
                    "cmake_minimum_required(VERSION 3.16)\nproject(app CXX)\n"
                    + "set(CMAKE_CXX_STANDARD 17)\nadd_executable(app src/main.cpp)\n");
    }
}
