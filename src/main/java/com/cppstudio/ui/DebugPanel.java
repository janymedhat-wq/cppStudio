package com.cppstudio.ui;

import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import javax.swing.*;
import javax.swing.text.BadLocationException;
import org.fife.ui.rtextarea.GutterIconInfo;

final class DebugPanel extends JPanel {
    private final EditorWorkspace editors;
    private final BuildPanel builder;
    private final Supplier<File> folder;
    private final JTextArea state = area(), log = area();
    private final Map<EditorWorkspace.Tab, List<GutterIconInfo>> breakpoints = new HashMap<>();
    private Process gdb;
    private boolean stopped;
    private EditorWorkspace.Tab marked;
    private Object mark;

    private static final Icon DOT = new Icon() {
        public int getIconWidth() { return 12; }
        public int getIconHeight() { return 12; }
        public void paintIcon(Component c, Graphics g, int x, int y) {
            g.setColor(new Color(244, 82, 82));
            g.fillOval(x + 1, y + 1, 10, 10);
        }
    };

    DebugPanel(EditorWorkspace editors, BuildPanel builder, Supplier<File> folder) {
        super(new BorderLayout());
        this.editors = editors;
        this.builder = builder;
        this.folder = folder;
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        button(buttons, "Start (F11)", this::start);
        button(buttons, "Breakpoint (F4)", this::toggle);
        button(buttons, "Step Over (F7)", () -> step("-exec-next"));
        button(buttons, "Step Into", () -> step("-exec-step"));
        button(buttons, "Step Out", () -> step("-exec-finish"));
        button(buttons, "Continue (F12)", () -> step("-exec-continue"));
        button(buttons, "Stop", this::stop);
        JTextField watch = new JTextField(14);
        watch.addActionListener(e -> { if (stopped) send("print " + watch.getText()); });
        buttons.add(new JLabel("Evaluate:"));
        buttons.add(watch);
        add(buttons, BorderLayout.NORTH);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(state), new JScrollPane(log));
        split.setResizeWeight(0.55);
        add(split);
    }

    private static JTextArea area() {
        JTextArea a = new JTextArea();
        a.setEditable(false);
        a.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        return a;
    }

    private static void button(JPanel row, String name, Runnable body) {
        JButton b = new JButton(name);
        b.addActionListener(e -> body.run());
        row.add(b);
    }

    void toggle() {
        var t = editors.current();
        if (t == null) return;
        var list = breakpoints.computeIfAbsent(t, k -> new ArrayList<>());
        int line = t.area.getCaretLineNumber();
        try {
            for (GutterIconInfo info : list)
                if (t.area.getLineOfOffset(info.getMarkedOffset()) == line) {
                    t.getGutter().removeTrackingIcon(info);
                    list.remove(info);
                    return;
                }
            t.setIconRowHeaderEnabled(true);
            list.add(t.getGutter().addLineTrackingIcon(line, DOT));
            if (gdb != null) log.append("Restart debugging to apply breakpoint changes.\n");
        } catch (BadLocationException ex) {
            log.append("Could not set a breakpoint there.\n");
        }
    }

    void start() {
        stop();
        builder.debugNext = this::launch;
        builder.build(editors, folder.get(), false);
        builder.debugNext = null;
    }

    private void launch(Path exe, Path base) {
        if (getParent() instanceof JTabbedPane tabs) tabs.setSelectedComponent(this);
        log.setText("");
        state.setText("");
        try {
            Process p = new ProcessBuilder("gdb", "-q", "--interpreter=mi2", exe.toString())
                    .directory(base.toFile()).redirectErrorStream(true).start();
            gdb = p;
            Thread reader = new Thread(() -> {
                try (var in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    for (String line; (line = in.readLine()) != null; ) {
                        String s = line;
                        SwingUtilities.invokeAndWait(() -> { if (gdb == p) handle(s); });
                    }
                } catch (Exception ignored) { /* gdb was closed */ }
            });
            reader.setDaemon(true);
            reader.start();
            if (System.getProperty("os.name").startsWith("Windows")) send("-gdb-set new-console on");
            int count = 0;
            for (var entry : breakpoints.entrySet()) {
                var t = entry.getKey();
                if (t.path == null || editors.indexOfComponent(t) < 0) continue;
                for (GutterIconInfo info : entry.getValue()) {
                    int line = t.area.getLineOfOffset(info.getMarkedOffset()) + 1;
                    send("-break-insert \"" + t.path.toString().replace('\\', '/') + ":" + line + "\"");
                    count++;
                }
            }
            if (count == 0) send("-break-insert main");
            send("-exec-run");
        } catch (IOException | BadLocationException ex) {
            log.append("Could not start gdb: " + ex.getMessage() + "\nIs gdb installed and on PATH?\n");
        }
    }

    void command(String mi) { step(mi); }

    private void step(String command) {
        if (gdb == null || !stopped) return;
        stopped = false;
        unmark();
        send(command);
    }

    private void send(String command) {
        if (gdb == null) return;
        try {
            gdb.getOutputStream().write((command + "\n").getBytes(StandardCharsets.UTF_8));
            gdb.getOutputStream().flush();
        } catch (IOException ex) {
            log.append("gdb is no longer running.\n");
        }
    }

    private void handle(String s) {
        if (s.startsWith("~\"")) state.append(unescape(s.substring(2, s.length() - 1)));
        else if (s.startsWith("^error")) log.append(unescape(field(s, "msg")) + "\n");
        else if (s.startsWith("*stopped")) {
            if (s.contains("reason=\"exited")) {
                log.append("Program finished.\n");
                stop();
                return;
            }
            stopped = true;
            show(unescape(field(s, "fullname")), field(s, "line"));
            state.setText("");
            send("info args");
            send("info locals");
            send("bt");
        } else if (!s.isEmpty() && "^*=&@(".indexOf(s.charAt(0)) < 0) log.append(s + "\n");
    }

    private static String field(String s, String key) {
        var m = Pattern.compile("\\b" + key + "=\"((?:\\\\.|[^\"\\\\])*)\"").matcher(s);
        return m.find() ? m.group(1) : "";
    }

    private static String unescape(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                c = s.charAt(++i);
                if (c == 'n') c = '\n';
                else if (c == 't') c = '\t';
            }
            out.append(c);
        }
        return out.toString();
    }

    private void show(String file, String line) {
        unmark();
        if (file.isEmpty() || line.isEmpty() || !new File(file).isFile()) return;
        Path path = Path.of(file).toAbsolutePath().normalize();
        editors.open(path);
        var t = editors.current();
        if (t == null || !path.equals(t.path)) return;
        try {
            int n = Integer.parseInt(line) - 1;
            t.area.setCaretPosition(t.area.getLineStartOffset(n));
            mark = t.area.addLineHighlight(n, new Color(210, 153, 34, 90));
            marked = t;
        } catch (BadLocationException ex) {
            log.append("Source no longer matches the program.\n");
        }
    }

    private void unmark() {
        if (marked != null) marked.area.removeLineHighlight(mark);
        marked = null;
    }

    void stop() {
        unmark();
        stopped = false;
        if (gdb == null) return;
        gdb.descendants().forEach(ProcessHandle::destroyForcibly);
        gdb.destroyForcibly();
        gdb = null;
    }
}
