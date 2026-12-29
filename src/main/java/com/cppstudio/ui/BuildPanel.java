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

    java.util.function.BiConsumer<Path, Path> debugNext;

    File inputNext;
    private File redirect;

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
        File inputFile = inputNext;
        inputNext = null;
        var debug = debugNext;
        debugNext = null;
        if (debug != null) { cmd.add("-g"); cmd.add("-O0"); }
        boolean isC = file.toString().toLowerCase().endsWith(".c");
        if (isC) {
            cmd.set(0, cmd.get(0).replace("clang++", "clang").replace("g++", "gcc"));
            cmd.set(1, cmd.get(1).replaceAll("\\+\\+\\d+", "17"));
        }
        List<List<String>> steps = new ArrayList<>();
        try {
            Files.createDirectories(exe.getParent());
            Files.deleteIfExists(exe);
            if (project) {
                cmd.add("-I" + base);
                cmd.add("-I" + base.resolve("include"));
                try (var walk = Files.walk(base)) {
                    walk.filter(p -> p.toString().matches(isC ? "(?i).*\\.c" : "(?i).*\\.(cpp|cc|cxx)"))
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
        if (isC) cmd.add("-lm");
        output.setText("> " + String.join(" ", cmd) + "\n");
        steps.add(cmd);
        chain(steps, base, code -> {
            compiled.accept(output.getText());
            print(code == 0 ? "[build successful]\n" : "[build failed, exit code " + code + "]\n");
            if (code == 0 && debug != null) debug.accept(exe, base);
            if (code == 0 && runAfter) {
                print("\n[running]\n");
                if (inputFile != null) print("[input from " + inputFile.getName() + "]\n");
                redirect = inputFile;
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
            ProcessBuilder pb = new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true);
            if (redirect != null) pb.redirectInput(redirect);
            redirect = null;
            Process p = pb.start();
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
