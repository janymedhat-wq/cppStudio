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

    private void send(String command) {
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
