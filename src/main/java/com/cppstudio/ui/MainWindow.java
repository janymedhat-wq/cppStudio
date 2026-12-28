package com.cppstudio.ui;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

public class MainWindow extends JFrame {
    private final JLabel status = new JLabel("Ready");
    private final JLabel position = new JLabel();
    private final EditorWorkspace editors = new EditorWorkspace(this::updateStatus);
    private final ProjectExplorer explorer = new ProjectExplorer(editors::open, editors::isOpen);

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

        JMenuBar menu = new JMenuBar();
        menu.add(menu("File", newFile, openFile, openFolder, save, saveAs, saveAll, close, exit));
        menu.add(menu("Edit", undo, redo, find));
        menu.add(menu("View", refresh));
        setJMenuBar(menu);

        JToolBar bar = new JToolBar();
        bar.setFloatable(false);
        for (Action a : new Action[]{newFile, openFile, openFolder, save, saveAll, undo, redo}) bar.add(a);
        bar.addSeparator();
        for (String later : new String[]{"Build", "Run", "Debug"}) {
            JButton b = new JButton(later);
            b.setEnabled(false);
            b.setToolTipText("Coming in a later feature script");
            bar.add(b);
        }
        add(bar, BorderLayout.NORTH);

        JTextArea output = new JTextArea("Compiler integration is not added yet.\n");
        output.setEditable(false);
        output.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        JTabbedPane bottom = new JTabbedPane();
        bottom.addTab("Compiler Output", new JScrollPane(output));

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
            explorer.setRoot(fc.getSelectedFile());
    }

    private void exit() {
        if (editors.confirmAll()) dispose();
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
