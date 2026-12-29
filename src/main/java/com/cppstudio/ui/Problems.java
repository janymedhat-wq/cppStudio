package com.cppstudio.ui;

import java.awt.event.*;
import java.nio.file.*;
import java.util.regex.Pattern;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

final class Problems extends JScrollPane {
    private static final Pattern LINE = Pattern.compile(
            "(?m)^(.+?):(\\d+):(\\d+): (fatal error|error|warning): (.*?)\\r?$");
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"Type", "Message", "File", "Line", "Column"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    int errors;

    Problems(EditorWorkspace editors) {
        JTable table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(1).setPreferredWidth(500);
        table.getColumnModel().getColumn(2).setPreferredWidth(250);
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int row = table.getSelectedRow();
                if (e.getClickCount() == 2 && row >= 0) jump(editors, row);
            }
        });
        setViewportView(table);
    }

    /** Fills the table from compiler output and returns how many problems were found. */
    int load(String output) {
        model.setRowCount(0);
        errors = 0;
        var m = LINE.matcher(output);
        while (m.find()) {
            if (!m.group(4).equals("warning")) errors++;
            model.addRow(new Object[]{m.group(4), m.group(5), m.group(1), m.group(2), m.group(3)});
        }
        return model.getRowCount();
    }

    private void jump(EditorWorkspace editors, int row) {
        try {
            Path file = Path.of((String) model.getValueAt(row, 2)).toAbsolutePath().normalize();
            editors.open(file);
            var tab = editors.current();
            if (tab == null || !file.equals(tab.path)) return;
            var a = tab.area;
            int line = Math.min(Integer.parseInt((String) model.getValueAt(row, 3)), a.getLineCount()) - 1;
            int column = Integer.parseInt((String) model.getValueAt(row, 4)) - 1;
            a.setCaretPosition(Math.min(a.getLineStartOffset(line) + column, a.getLineEndOffset(line)
                    - (line < a.getLineCount() - 1 ? 1 : 0)));
            a.requestFocusInWindow();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Could not open that location.\n" + ex);
        }
    }
}
