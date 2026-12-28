package com.cppstudio.ui;

import java.awt.*;
import javax.swing.*;
import org.fife.ui.rtextarea.*;

final class FindDialog {
    static void open(JFrame owner, EditorWorkspace editors) {
        JDialog d = new JDialog(owner, "Find / Replace");
        JTextField find = new JTextField(22), with = new JTextField(22);
        JCheckBox matchCase = new JCheckBox("Match case");
        JLabel result = new JLabel(" ");
        JPanel fields = new JPanel(new GridLayout(0, 1, 4, 4));
        for (JComponent c : new JComponent[]{new JLabel("Find"), find,
                new JLabel("Replace with"), with, matchCase, result}) fields.add(c);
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
