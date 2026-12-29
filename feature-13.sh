#!/usr/bin/env bash
set -e
[ -f src/main/java/com/cppstudio/ui/Extras.java ] || { echo "Run feature-12.sh first, inside the CppStudio folder."; exit 1; }
grep -q setIconImages src/main/java/com/cppstudio/ui/MainWindow.java || { echo "Run feature-12.sh first."; exit 1; }
cp -r src "src.backup.$(date +%s)"
cat > src/main/java/com/cppstudio/ui/NewFileDialog.java <<'__END__'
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
__END__
cat > src/main/java/com/cppstudio/ui/Settings.java <<'__END__'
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
__END__
cat > src/main/java/com/cppstudio/ui/MainWindow.java <<'__END__'
package com.cppstudio.ui;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

public class MainWindow extends JFrame {
    private final JLabel status = new JLabel("Ready");
    private final JLabel position = new JLabel();
    private final EditorWorkspace editors = new EditorWorkspace(this::updateStatus);
    private final ProjectExplorer explorer = new ProjectExplorer(editors::open, editors::isOpen);

    private final BuildPanel builder = new BuildPanel();
    private java.io.File folder;

    private final JMenu recent = new JMenu("Recent Projects");
    private SearchPanel search;
    private JTabbedPane results;

    private final TerminalPanel terminal = new TerminalPanel(() -> folder);

    public MainWindow() {
        super("CppStudio");
        setIconImages(Icons.appImages());
        setSize(1280, 780);
        setMinimumSize(new Dimension(900, 560));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { exit(); }
        });

        Action newFile = action("New", "control N", () -> editors.newFile(""));
        Action openFile = action("Open File", "control O", this::openFile);
        Action openFolder = action("Open Folder", "control shift O", this::openFolder);
        Action save = action("Save", "control S", () -> editors.save(editors.current(), false));
        Action saveAs = action("Save As", "control shift S", () -> editors.save(editors.current(), true));
        Action saveAll = action("Save All", "control alt S", editors::saveAll);
        Action close = action("Close Tab", "control W", () -> editors.close(editors.current()));
        Action exit = action("Exit", "control Q", this::exit);
        Action undo = action("Undo", "control Z", () -> {
            if (editors.current() != null) editors.current().area.undoLastAction();
        });
        Action redo = action("Redo", "control Y", () -> {
            if (editors.current() != null) editors.current().area.redoLastAction();
        });
        Action refresh = action("Refresh Explorer", "F5", explorer::refresh);

        Action find = action("Find / Replace", "control F", () -> FindDialog.open(this, editors));

        Action build = action("Build", "F9", () -> builder.build(editors, folder, false));
        Action run = action("Run", "F10", () -> builder.build(editors, folder, true));
        Action stop = action("Stop", "shift F10", builder::stop);

        Action newProject = action("New Project", "control shift N", this::newProject);

        Action findAll = action("Search in Project", "control shift F", this::searchProject);

        Action fromTemplate = action("New File...", "control alt N", () -> {
            var file = NewFileDialog.ask(this, folder);
            if (file == null) return;
            explorer.refresh();
            editors.open(file);
        });

        JMenuBar menu = new JMenuBar();
        JMenu fileMenu = menu("File", newProject, newFile, openFile, openFolder, save, saveAs, saveAll, close, exit);
        fileMenu.insert(recent, 4);
        fileMenu.insert(fromTemplate, 2);
        menu.add(fileMenu);
        menu.add(menu("Edit", undo, redo, find, findAll));
        menu.add(Appearance.viewMenu(this, editors, refresh));
        menu.add(menu("Build", build, run, stop));
        menu.add(menu("Tools", action("Settings", "control alt P", () -> Settings.show(this))));
        Extras.addMenus(menu, this, () -> folder, builder, () -> terminal,
                c -> results.setSelectedComponent(c));
        setJMenuBar(menu);

        JToolBar bar = new JToolBar();
        bar.setFloatable(false);
        bar.add(newProject);
        for (Action a : new Action[]{newFile, openFile, openFolder, save, saveAll, undo, redo}) bar.add(a);
        bar.addSeparator();
        for (Action a : new Action[]{build, run, stop}) bar.add(a);
        Icons.apply(bar);
        add(bar, BorderLayout.NORTH);

        JTabbedPane bottom = new JTabbedPane();
        bottom.addTab("Build and Run", builder);
        Problems problems = new Problems(editors);
        bottom.addTab("Problems", problems);
        search = new SearchPanel(editors);
        results = bottom;
        bottom.addTab("Search Results", search);
        bottom.addTab("Terminal", terminal);
        Recent.fill(recent, this::openRecent);
        builder.compiled = text -> {
            int count = problems.load(text);
            bottom.setTitleAt(1, "Problems (" + count + ")");
            bottom.setSelectedIndex(problems.errors > 0 ? 1 : 0);
        };

        explorer.setBorder(BorderFactory.createTitledBorder("Project Explorer"));
        JSplitPane right = new JSplitPane(JSplitPane.VERTICAL_SPLIT, editors, bottom);
        right.setResizeWeight(0.75);
        right.setDividerLocation(500);
        JSplitPane main = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, explorer, right);
        main.setDividerLocation(240);
        add(main);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        footer.add(status, BorderLayout.WEST);
        footer.add(position, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);

        editors.newFile("""
                #include <iostream>

                int main() {
                    std::cout << "Hello from CppStudio!\\n";
                    return 0;
                }
                """);

        folder = Session.restore(this, editors);
        if (folder != null) useFolder();
    }

    private void updateStatus() {
        var t = editors == null ? null : editors.current();
        if (t == null) {
            position.setText("");
            status.setText("Ready");
            return;
        }
        var a = t.area;
        status.setText(t.path == null ? "Ready" : t.path.toString());
        position.setText("Ln " + (a.getCaretLineNumber() + 1) + ", Col "
                + (a.getCaretOffsetFromLineStart() + 1) + "    Spaces: 4    UTF-8    C++");
    }

    private void openFile() {
        JFileChooser fc = new JFileChooser();
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION)
            editors.open(fc.getSelectedFile().toPath());
    }

    private void openFolder() {
        JFileChooser fc = new JFileChooser();
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION)
        {
            folder = fc.getSelectedFile();
            useFolder();
        }
    }

    private void newProject() {
        var dir = NewProject.ask(this);
        if (dir == null) return;
        folder = dir.toFile();
        useFolder();
        var main = dir.resolve("src").resolve("main.cpp");
        if (java.nio.file.Files.exists(main)) editors.open(main);
    }

    private void useFolder() {
        explorer.setRoot(folder);
        Recent.add(folder);
        Recent.fill(recent, this::openRecent);
    }

    private void openRecent(java.io.File dir) {
        folder = dir;
        useFolder();
    }

    private void searchProject() {
        if (folder == null) {
            JOptionPane.showMessageDialog(this, "Open a project folder first.");
            return;
        }
        String query = JOptionPane.showInputDialog(this, "Search in project for:");
        if (query == null || query.isEmpty()) return;
        int tab = results.indexOfComponent(search);
        results.setSelectedIndex(tab);
        search.search(folder.toPath().toAbsolutePath().normalize(), query,
                n -> results.setTitleAt(tab, "Search Results (" + n + ")"));
    }

    private void exit() {
        if (!editors.confirmAll()) return;
        builder.stop();
        terminal.stop();
        Session.save(this, editors, folder);
        dispose();
    }

    private static Action action(String name, String key, Runnable body) {
        Action a = new AbstractAction(name) {
            @Override public void actionPerformed(ActionEvent e) { body.run(); }
        };
        a.putValue(Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke(key));
        return a;
    }

    private static JMenu menu(String name, Action... actions) {
        JMenu m = new JMenu(name);
        for (Action a : actions) m.add(a);
        return m;
    }
}
__END__
echo "feature-13 added. Now run: bash run.sh"
