package com.cppstudio.ui;

import java.awt.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.function.*;
import javax.swing.*;
import javax.swing.event.*;

final class Extras {
    static final Path TEMPLATES = Path.of(System.getProperty("user.home"), ".cppstudio", "templates");

    static List<String> templates() {
        String[] names = TEMPLATES.toFile().list();
        if (names == null) return List.of();
        Arrays.sort(names);
        return List.of(names);
    }

    static void copy(Path from, Path to) throws IOException {
        try (var walk = Files.walk(from)) {
            for (Path p : walk.toList()) {
                Path rel = from.relativize(p);
                if (rel.startsWith("build") || rel.startsWith(".git")) continue;
                Path target = to.resolve(rel);
                if (Files.isDirectory(p)) Files.createDirectories(target);
                else Files.copy(p, target);
            }
        }
    }

    static void addMenus(JMenuBar bar, JFrame w, Supplier<File> folder, BuildPanel builder,
                         Supplier<TerminalPanel> terminal, Consumer<Component> show) {
        JMenu project = new JMenu("Project");
        item(project, "Save as Template...", () -> withFolder(w, folder, dir -> saveTemplate(w, dir)));
        item(project, "Generate Makefile", () -> withFolder(w, folder, dir -> makefile(w, dir)));
        bar.add(project);

        JMenu git = new JMenu("Git");
        for (String[] c : new String[][]{{"Status", "status"}, {"Diff", "diff"}, {"Pull", "pull"}, {"Push", "push"}})
            item(git, c[0], () -> withFolder(w, folder, dir -> {
                show.accept(builder);
                builder.command(List.of("git", "--no-pager", c[1]), dir, () -> { });
            }));
        item(git, "Commit All...", () -> withFolder(w, folder, dir -> {
            String message = JOptionPane.showInputDialog(w, "Commit message:");
            if (message == null || message.isBlank()) return;
            show.accept(builder);
            builder.command(List.of("git", "add", "-A"), dir,
                    () -> builder.command(List.of("git", "commit", "-m", message), dir, () -> { }));
        }));
        bar.add(git);

        JMenu tools = new JMenu("My Tools");
        tools.addMenuListener(new MenuListener() {
            public void menuSelected(MenuEvent e) {
                tools.removeAll();
                item(tools, "Manage Tools...", () -> manage(w));
                tools.addSeparator();
                for (String line : Settings.PREFS.get("tools", "").split("\n")) {
                    String[] part = line.split("=", 2);
                    if (part.length == 2) item(tools, part[0].trim(), () -> {
                        show.accept(terminal.get());
                        terminal.get().send(part[1].trim());
                    });
                }
            }
            public void menuDeselected(MenuEvent e) { }
            public void menuCanceled(MenuEvent e) { }
        });
        bar.add(tools);
    }

    private static void item(JMenu menu, String name, Runnable body) {
        menu.add(name).addActionListener(e -> body.run());
    }

    private static void withFolder(Component w, Supplier<File> folder, Consumer<Path> body) {
        File f = folder.get();
        if (f == null) JOptionPane.showMessageDialog(w, "Open a project folder first.");
        else body.accept(f.toPath().toAbsolutePath().normalize());
    }

    private static void manage(Component w) {
        JTextArea area = new JTextArea(Settings.PREFS.get("tools", ""), 8, 50);
        Object[] form = {"One tool per line:  Name = command", new JScrollPane(area)};
        if (JOptionPane.showConfirmDialog(w, form, "Tools Manager",
                JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION)
            Settings.PREFS.put("tools", area.getText());
    }

    private static void saveTemplate(Component w, Path dir) {
        String name = JOptionPane.showInputDialog(w, "Template name:");
        if (name == null || !name.matches("[A-Za-z0-9_-][A-Za-z0-9 _-]*")) return;
        try {
            Path target = TEMPLATES.resolve(name);
            if (Files.exists(target)) throw new IOException("That template already exists.");
            copy(dir, target);
            JOptionPane.showMessageDialog(w, "Template saved. Pick it in New Project.");
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(w, "Could not save template.\n" + ex.getMessage());
        }
    }

    private static void makefile(Component w, Path dir) {
        Path out = dir.resolve("Makefile");
        if (Files.exists(out) && JOptionPane.showConfirmDialog(w, "Replace the existing Makefile?",
                "Makefile", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        try (var walk = Files.walk(dir)) {
            List<String> files = walk.filter(Files::isRegularFile)
                    .map(p -> dir.relativize(p).toString().replace('\\', '/'))
                    .filter(p -> !p.startsWith("build/")).sorted().toList();
            List<String> sources = files.stream()
                    .filter(f -> f.matches("(?i).*\\.(cpp|cc|cxx|rc)")).toList();
            if (sources.stream().anyMatch(f -> f.contains(" ")))
                throw new IOException("Make cannot handle spaces in source file names.");
            String headers = String.join(" ", files.stream()
                    .filter(f -> f.matches("(?i).*\\.(h|hpp|hh|hxx)") && !f.contains(" ")).toList());
            List<String> cmd = Settings.command();
            String app = System.getProperty("os.name").startsWith("Windows") ? "app.exe" : "app";
            StringBuilder objects = new StringBuilder(), rules = new StringBuilder();
            for (String s : sources) {
                String o = s + ".o";
                objects.append(' ').append(o);
                rules.append("\n" + o + ": " + s + " " + headers + "\n\t" + (s.toLowerCase().endsWith(".rc")
                        ? "windres $< -O coff -o $@" : "$(CXX) $(CXXFLAGS) -c $< -o $@") + "\n");
            }
            Files.writeString(out, "CXX = \"" + cmd.get(0) + "\"\nCXXFLAGS = "
                    + String.join(" ", cmd.subList(1, cmd.size())) + " -I. -Iinclude\nLDFLAGS = "
                    + String.join(" ", Settings.linkerFlags()) + "\nOBJ =" + objects + "\n\n" + app
                    + ": $(OBJ)\n\t$(CXX) $(OBJ) -o $@ $(LDFLAGS)\n" + rules
                    + "\nclean:\n\t$(RM) $(OBJ) " + app + "\n");
            JOptionPane.showMessageDialog(w, "Makefile created. Press F5 to see it.");
        } catch (IOException | UncheckedIOException ex) {
            JOptionPane.showMessageDialog(w, "Could not create Makefile.\n" + ex.getMessage());
        }
    }
}
