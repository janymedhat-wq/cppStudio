package com.cppstudio.ui;

import java.awt.event.*;
import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

final class SearchPanel extends JScrollPane {
    private record Hit(Path file, int line, int column, String text) { }

    private final List<Hit> hits = new ArrayList<>();
    private final DefaultTableModel model = new DefaultTableModel(new String[]{"File", "Line", "Text"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private int latest, length;

    SearchPanel(EditorWorkspace editors) {
        JTable table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(2).setPreferredWidth(600);
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int row = table.getSelectedRow();
                if (e.getClickCount() == 2 && row >= 0) jump(editors, hits.get(row));
            }
        });
        setViewportView(table);
    }

    void search(Path root, String query, IntConsumer done) {
        int id = ++latest;
        new SwingWorker<List<Hit>, Void>() {
            @Override protected List<Hit> doInBackground() throws IOException {
                return find(root, query);
            }
            @Override protected void done() {
                if (id != latest) return;
                try {
                    List<Hit> found = get();
                    hits.clear();
                    model.setRowCount(0);
                    length = query.length();
                    for (Hit h : found) {
                        hits.add(h);
                        model.addRow(new Object[]{root.relativize(h.file).toString(), h.line + 1, h.text.strip()});
                    }
                    done.accept(found.size());
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(SearchPanel.this, "Search failed.\n" + ex);
                }
            }
        }.execute();
    }

    private static List<Hit> find(Path root, String query) throws IOException {
        Pattern p = Pattern.compile(Pattern.quote(query), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        List<Hit> found = new ArrayList<>();
        Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) {
                String n = d.equals(root) ? "" : d.getFileName().toString();
                return n.matches("build|out|target|lib|\\.git|src\\.backup.*")
                        ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) {
                if (!f.toString().matches("(?i).*\\.(c|cpp|cc|cxx|h|hpp|hh|hxx|txt|md|cmake|json)")
                        || a.size() > 2_000_000) return FileVisitResult.CONTINUE;
                try {
                    List<String> lines = Files.readAllLines(f);
                    for (int i = 0; i < lines.size() && found.size() < 1000; i++) {
                        var m = p.matcher(lines.get(i));
                        if (m.find()) found.add(new Hit(f, i, m.start(), lines.get(i)));
                    }
                } catch (IOException skipped) { /* not UTF-8 or unreadable */ }
                return found.size() < 1000 ? FileVisitResult.CONTINUE : FileVisitResult.TERMINATE;
            }
            @Override public FileVisitResult visitFileFailed(Path f, IOException e) {
                return FileVisitResult.CONTINUE;
            }
        });
        return found;
    }

    private void jump(EditorWorkspace editors, Hit h) {
        Path file = h.file.toAbsolutePath().normalize();
        editors.open(file);
        var tab = editors.current();
        if (tab == null || !file.equals(tab.path)) return;
        var a = tab.area;
        try {
            int start = a.getLineStartOffset(Math.min(h.line, a.getLineCount() - 1)) + h.column;
            int end = a.getDocument().getLength();
            a.select(Math.min(start, end), Math.min(start + length, end));
            a.requestFocusInWindow();
        } catch (javax.swing.text.BadLocationException ex) {
            JOptionPane.showMessageDialog(this, "That line no longer exists.");
        }
    }
}
