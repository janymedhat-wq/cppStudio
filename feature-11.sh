#!/usr/bin/env bash
set -e
[ -f src/main/java/com/cppstudio/ui/TerminalPanel.java ] || { echo "Run feature-10.sh first, inside the CppStudio folder."; exit 1; }
cp -r src "src.backup.$(date +%s)"
cat > src/main/java/com/cppstudio/ui/Extras.java <<'__END__'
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
__END__
cat > src/main/java/com/cppstudio/ui/BuildPanel.java <<'__END__'
package com.cppstudio.ui;

import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.function.IntConsumer;
import javax.swing.*;

final class BuildPanel extends JPanel {
    private final JTextArea output = new JTextArea();
    private Process process;

    java.util.function.Consumer<String> compiled = text -> { };

    BuildPanel() {
        super(new BorderLayout());
        output.setEditable(false);
        output.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        JTextField input = new JTextField();
        input.addActionListener(e -> {
            if (process == null) return;
            try {
                process.getOutputStream().write((input.getText() + "\n").getBytes(StandardCharsets.UTF_8));
                process.getOutputStream().flush();
                print(input.getText() + "\n");
                input.setText("");
            } catch (IOException ex) { print("[input closed]\n"); }
        });
        JButton eof = new JButton("End Input");
        eof.addActionListener(e -> {
            if (process == null) return;
            try { process.getOutputStream().close(); } catch (IOException ex) { print("[input closed]\n"); }
        });
        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.add(new JLabel(" Program input:"), BorderLayout.WEST);
        row.add(input);
        row.add(eof, BorderLayout.EAST);
        add(new JScrollPane(output));
        add(row, BorderLayout.SOUTH);
    }

    void build(EditorWorkspace editors, File folder, boolean runAfter) {
        if (process != null) { print("[busy: press Stop first]\n"); return; }
        var tab = editors.current();
        if (tab == null) return;
        if (tab.path == null && !editors.save(tab, false)) return;
        editors.saveAll();
        for (Component c : editors.getComponents())
            if (c instanceof EditorWorkspace.Tab t && t.dirty) return;

        Path file = tab.path;
        boolean project = folder != null && file.startsWith(folder.toPath().toAbsolutePath().normalize());
        Path base = project ? folder.toPath().toAbsolutePath().normalize() : file.getParent();
        Path exe = base.resolve("build").resolve(
                System.getProperty("os.name").startsWith("Windows") ? "app.exe" : "app");
        List<String> cmd = new ArrayList<>(Settings.command());
        List<List<String>> steps = new ArrayList<>();
        try {
            Files.createDirectories(exe.getParent());
            Files.deleteIfExists(exe);
            if (project) {
                cmd.add("-I" + base);
                cmd.add("-I" + base.resolve("include"));
                try (var walk = Files.walk(base)) {
                    walk.filter(p -> p.toString().matches("(?i).*\\.(cpp|cc|cxx)"))
                        .filter(p -> !p.startsWith(exe.getParent()))
                        .forEach(p -> cmd.add(p.toString()));
                }
                if (exe.toString().endsWith(".exe")) try (var walk = Files.walk(base)) {
                    for (Path rc : walk.filter(p -> p.toString().toLowerCase().endsWith(".rc")).toList()) {
                        Path object = exe.resolveSibling("res" + steps.size() + ".o");
                        steps.add(List.of("windres", rc.toString(), "-O", "coff", "-o", object.toString()));
                        cmd.add(object.toString());
                    }
                }
            } else cmd.add(file.toString());
        } catch (IOException | UncheckedIOException ex) {
            print("[build setup failed] " + ex + "\n");
            return;
        }
        cmd.add("-o");
        cmd.add(exe.toString());
        cmd.addAll(Settings.linkerFlags());
        output.setText("> " + String.join(" ", cmd) + "\n");
        steps.add(cmd);
        chain(steps, base, code -> {
            compiled.accept(output.getText());
            print(code == 0 ? "[build successful]\n" : "[build failed, exit code " + code + "]\n");
            if (code == 0 && runAfter) {
                print("\n[running]\n");
                start(List.of(exe.toString()), base,
                        c -> print("\n[program finished with exit code " + c + "]\n"));
            }
        });
    }

    private void chain(List<List<String>> steps, Path dir, IntConsumer done) {
        start(steps.get(0), dir, code -> {
            if (code == 0 && steps.size() > 1) chain(steps.subList(1, steps.size()), dir, done);
            else done.accept(code);
        });
    }

    void command(List<String> cmd, Path dir, Runnable then) {
        if (process != null) { print("[busy: press Stop first]\n"); return; }
        print("\n> " + String.join(" ", cmd) + "\n");
        start(cmd, dir, code -> {
            print("[exit code " + code + "]\n");
            if (code == 0) then.run();
        });
    }

    private void start(List<String> cmd, Path dir, IntConsumer done) {
        try {
            Process p = new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true).start();
            process = p;
            Thread reader = new Thread(() -> {
                try (var in = new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8)) {
                    char[] buf = new char[4096];
                    for (int n; (n = in.read(buf)) != -1; ) {
                        String s = new String(buf, 0, n);
                        SwingUtilities.invokeAndWait(() -> print(s));
                    }
                } catch (Exception ex) {
                    SwingUtilities.invokeLater(() -> print("[output stopped] " + ex + "\n"));
                }
                int code = p.onExit().join().exitValue();
                SwingUtilities.invokeLater(() -> { process = null; done.accept(code); });
            });
            reader.setDaemon(true);
            reader.start();
        } catch (IOException ex) {
            print("[could not start " + cmd.get(0) + "] " + ex.getMessage()
                    + "\nIs it installed and on your PATH?\n");
        }
    }

    void stop() {
        if (process == null) return;
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }

    private void print(String s) {
        output.append(s);
        int extra = output.getDocument().getLength() - 200_000;
        if (extra > 0) output.replaceRange("", 0, extra);
        output.setCaretPosition(output.getDocument().getLength());
    }
}
__END__
cat > src/main/java/com/cppstudio/ui/TerminalPanel.java <<'__END__'
package com.cppstudio.ui;

import java.awt.*;
import java.io.*;
import java.nio.charset.Charset;
import java.util.function.Supplier;
import javax.swing.*;

final class TerminalPanel extends JPanel {
    private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");
    private final Charset charset = Charset.forName(System.getProperty("native.encoding", "UTF-8"));
    private final JTextArea output = new JTextArea();
    private final Supplier<File> folder;
    private Process shell;

    TerminalPanel(Supplier<File> folder) {
        super(new BorderLayout());
        this.folder = folder;
        output.setEditable(false);
        output.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        JTextField input = new JTextField();
        input.addActionListener(e -> {
            send(input.getText());
            input.setText("");
        });
        JButton restart = new JButton("Restart");
        restart.addActionListener(e -> { stop(); output.setText(""); send(""); });
        JButton external = new JButton("Open System Terminal");
        external.addActionListener(e -> external());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        buttons.add(restart);
        buttons.add(external);
        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.add(new JLabel(" Command:"), BorderLayout.WEST);
        row.add(input);
        row.add(buttons, BorderLayout.EAST);
        add(new JScrollPane(output));
        add(row, BorderLayout.SOUTH);
    }

    private File directory() {
        File f = folder.get();
        return f != null && f.isDirectory() ? f : new File(System.getProperty("user.home"));
    }

    void send(String command) {
        try {
            if (shell == null || !shell.isAlive()) start();
            if (!WINDOWS) print("$ " + command + "\n");
            shell.getOutputStream().write((command + System.lineSeparator()).getBytes(charset));
            shell.getOutputStream().flush();
        } catch (IOException ex) {
            print("[terminal error] " + ex.getMessage() + "\n");
        }
    }

    private void start() throws IOException {
        Process p = new ProcessBuilder(WINDOWS ? "cmd.exe" : "bash")
                .directory(directory()).redirectErrorStream(true).start();
        shell = p;
        Thread reader = new Thread(() -> {
            try (var in = new InputStreamReader(p.getInputStream(), charset)) {
                char[] buf = new char[4096];
                for (int n; (n = in.read(buf)) != -1; ) {
                    String s = new String(buf, 0, n);
                    SwingUtilities.invokeAndWait(() -> { if (shell == p) print(s); });
                }
            } catch (Exception ignored) { /* shell was closed */ }
        });
        reader.setDaemon(true);
        reader.start();
    }

    private void external() {
        String dir = directory().getAbsolutePath();
        String os = System.getProperty("os.name");
        try {
            ProcessBuilder pb = WINDOWS ? new ProcessBuilder("cmd", "/c", "start", "cmd")
                    : os.startsWith("Mac") ? new ProcessBuilder("open", "-a", "Terminal", dir)
                    : new ProcessBuilder("x-terminal-emulator");
            pb.directory(directory()).start();
        } catch (IOException ex) {
            print("[could not open a terminal] " + ex.getMessage() + "\n");
        }
    }

    void stop() {
        if (shell == null) return;
        shell.descendants().forEach(ProcessHandle::destroyForcibly);
        shell.destroyForcibly();
        shell = null;
    }

    private void print(String s) {
        output.append(s);
        int extra = output.getDocument().getLength() - 200_000;
        if (extra > 0) output.replaceRange("", 0, extra);
        output.setCaretPosition(output.getDocument().getLength());
    }
}
__END__
cat > src/main/java/com/cppstudio/ui/NewProject.java <<'__END__'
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
__END__
cat > src/main/java/com/cppstudio/ui/FindDialog.java <<'__END__'
package com.cppstudio.ui;

import java.awt.*;
import javax.swing.*;
import org.fife.ui.rtextarea.*;

final class FindDialog {
    static void open(JFrame owner, EditorWorkspace editors) {
        JDialog d = new JDialog(owner, "Find / Replace");
        JTextField find = new JTextField(22), with = new JTextField(22);
        JCheckBox matchCase = new JCheckBox("Match case");
        JCheckBox word = new JCheckBox("Whole word"), regex = new JCheckBox("Regular expression");
        JLabel result = new JLabel(" ");
        JPanel fields = new JPanel(new GridLayout(0, 1, 4, 4));
        for (JComponent c : new JComponent[]{new JLabel("Find"), find,
                new JLabel("Replace with"), with, matchCase, word, regex, result}) fields.add(c);
        JPanel buttons = new JPanel();
        for (String name : new String[]{"Find Next", "Replace", "Replace All"}) {
            JButton b = new JButton(name);
            buttons.add(b);
            b.addActionListener(e -> {
                var tab = editors.current();
                if (tab == null || find.getText().isEmpty()) return;
                SearchContext ctx = new SearchContext(find.getText(), matchCase.isSelected());
                ctx.setReplaceWith(with.getText());
                ctx.setSearchWrap(true);
                ctx.setWholeWord(word.isSelected());
                ctx.setRegularExpression(regex.isSelected());
                if (regex.isSelected()) try {
                    java.util.regex.Pattern.compile(find.getText());
                } catch (java.util.regex.PatternSyntaxException ex) {
                    result.setText("Invalid expression");
                    return;
                }
                if (name.equals("Replace All"))
                    result.setText(SearchEngine.replaceAll(tab.area, ctx).getCount() + " replaced");
                else {
                    var r = name.equals("Replace") ? SearchEngine.replace(tab.area, ctx)
                            : SearchEngine.find(tab.area, ctx);
                    result.setText(r.wasFound() || r.getCount() > 0 ? " " : "Not found");
                }
            });
            if (name.equals("Find Next")) d.getRootPane().setDefaultButton(b);
        }
        fields.setBorder(BorderFactory.createEmptyBorder(10, 10, 0, 10));
        d.add(fields);
        d.add(buttons, BorderLayout.SOUTH);
        d.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        d.pack();
        d.setLocationRelativeTo(owner);
        d.setVisible(true);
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

        JMenuBar menu = new JMenuBar();
        JMenu fileMenu = menu("File", newProject, newFile, openFile, openFolder, save, saveAs, saveAll, close, exit);
        fileMenu.insert(recent, 4);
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
echo "feature-11 added. Now run: bash run.sh"
