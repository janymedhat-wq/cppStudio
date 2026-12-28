package com.cppstudio.ui;

import java.awt.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.function.BiConsumer;
import javax.swing.*;
import javax.swing.event.*;
import org.fife.ui.rsyntaxtextarea.*;
import org.fife.ui.rtextarea.RTextScrollPane;

public class EditorWorkspace extends JTabbedPane {
    static final class Tab extends RTextScrollPane {
        final RSyntaxTextArea area;
        Path path;
        boolean dirty, crlf;
        Tab(RSyntaxTextArea area) { super(area); this.area = area; }
        String name() { return path == null ? "untitled.cpp" : path.getFileName().toString(); }
    }

    private final Runnable onChange;

    public EditorWorkspace(Runnable onChange) {
        this.onChange = onChange;
        putClientProperty("JTabbedPane.tabClosable", true);
        putClientProperty("JTabbedPane.tabCloseCallback",
                (BiConsumer<JTabbedPane, Integer>) (p, i) -> close((Tab) getComponentAt(i)));
        addChangeListener(e -> onChange.run());
    }

    Tab current() { return (Tab) getSelectedComponent(); }

    public void newFile(String text) {
        Tab t = create(text);
        show(t);
    }

    private Tab create(String text) {
        RSyntaxTextArea a = new RSyntaxTextArea();
        a.setSyntaxEditingStyle(SyntaxConstants.SYNTAX_STYLE_CPLUSPLUS);
        a.setCodeFoldingEnabled(true);
        a.setTabSize(4);
        a.setTabsEmulated(true);
        try (var in = RSyntaxTextArea.class.getResourceAsStream(
                "/org/fife/ui/rsyntaxtextarea/themes/dark.xml")) {
            Theme.load(in).apply(a);
        } catch (IOException e) {
            System.err.println("Editor theme not loaded: " + e);
        }
        a.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 15));
        a.setText(text);
        a.setCaretPosition(0);
        a.discardAllEdits();
        Tab t = new Tab(a);
        a.setBackground(Color.BLACK); // BLACK-THEME
        a.setCurrentLineHighlightColor(new Color(22, 22, 22));
        t.getGutter().setBackground(Color.BLACK);
        a.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { mark(t, true); }
            public void removeUpdate(DocumentEvent e) { mark(t, true); }
            public void changedUpdate(DocumentEvent e) { }
        });
        a.addCaretListener(e -> onChange.run());
        return t;
    }

    private void show(Tab t) {
        addTab(t.name(), t);
        setSelectedComponent(t);
        t.area.requestFocusInWindow();
    }

    private void mark(Tab t, boolean dirty) {
        t.dirty = dirty;
        int i = indexOfComponent(t);
        if (i >= 0) setTitleAt(i, (dirty ? "● " : "") + t.name());
        onChange.run();
    }

    private Tab find(Path p) {
        for (Component c : getComponents())
            if (c instanceof Tab t && p.equals(t.path)) return t;
        return null;
    }

    boolean isOpen(Path target) {
        Path p = target.toAbsolutePath().normalize();
        for (Component c : getComponents())
            if (c instanceof Tab t && t.path != null && t.path.startsWith(p)) return true;
        return false;
    }

    public void open(Path file) {
        Path p = file.toAbsolutePath().normalize();
        Tab existing = find(p);
        if (existing != null) { setSelectedComponent(existing); return; }
        try {
            String s = Files.readString(p);
            Tab t = create(s.replace("\r\n", "\n"));
            t.path = p;
            t.crlf = s.contains("\r\n");
            show(t);
        } catch (IOException e) {
            error("Could not open " + p + " (is it a UTF-8 text file?)\n" + e);
        }
    }

    boolean save(Tab t, boolean saveAs) {
        if (t == null) return false;
        Path p = t.path;
        if (p == null || saveAs) {
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(p == null ? new java.io.File("main.cpp") : p.toFile());
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return false;
            p = fc.getSelectedFile().toPath().toAbsolutePath().normalize();
            Tab other = find(p);
            if (other != null && other != t) { error("That file is open in another tab."); return false; }
            if (Files.exists(p) && !p.equals(t.path) && JOptionPane.showConfirmDialog(this,
                    "Overwrite " + p.getFileName() + "?", "Confirm", JOptionPane.YES_NO_OPTION)
                    != JOptionPane.YES_OPTION) return false;
        }
        try {
            String s = t.area.getText();
            Files.writeString(p, t.crlf ? s.replace("\n", "\r\n") : s);
            t.path = p;
            mark(t, false);
            return true;
        } catch (IOException e) {
            error("Could not save " + p + "\n" + e);
            return false;
        }
    }

    void saveAll() {
        for (Component c : getComponents())
            if (c instanceof Tab t && t.dirty && !save(t, false)) return;
    }

    boolean confirm(Tab t) {
        if (!t.dirty) return true;
        setSelectedComponent(t);
        int r = JOptionPane.showConfirmDialog(this, "Save changes to " + t.name() + "?",
                "Unsaved changes", JOptionPane.YES_NO_CANCEL_OPTION);
        return r == JOptionPane.NO_OPTION || (r == JOptionPane.YES_OPTION && save(t, false));
    }

    void close(Tab t) {
        if (t != null && confirm(t)) remove(t);
    }

    boolean confirmAll() {
        for (Component c : getComponents())
            if (c instanceof Tab t && !confirm(t)) return false;
        return true;
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(this, message, "Error", JOptionPane.ERROR_MESSAGE);
    }
}
