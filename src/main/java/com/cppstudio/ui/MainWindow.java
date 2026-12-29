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

    private DebugPanel debugger;

    public MainWindow() {
        super("CppStudio");
        setIconImages(Icons.appImages());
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
        JFileChooser inputs = new JFileChooser();
        Action runInput = action("Run with Input File...", "control F10", () -> {
            if (folder != null && inputs.getSelectedFile() == null) inputs.setCurrentDirectory(folder);
            if (inputs.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
            builder.inputNext = inputs.getSelectedFile();
            builder.build(editors, folder, true);
            builder.inputNext = null;
        });

        Action newProject = action("New Project", "control shift N", this::newProject);

        Action findAll = action("Search in Project", "control shift F", this::searchProject);

        Action fromTemplate = action("New File...", "control alt N", () -> {
            var file = NewFileDialog.ask(this, folder);
            if (file == null) return;
            explorer.refresh();
            editors.open(file);
        });

        JMenuBar menu = new JMenuBar();
        JMenu fileMenu = menu("File", newProject, newFile, openFile, openFolder, save, saveAs, saveAll, close, exit);
        fileMenu.insert(recent, 4);
        fileMenu.insert(fromTemplate, 2);
        menu.add(fileMenu);
        menu.add(menu("Edit", undo, redo, find, findAll));
        menu.add(Appearance.viewMenu(this, editors, refresh));
        menu.add(menu("Build", build, run, runInput, stop));
        menu.add(menu("Tools", action("Settings", "control alt P", () -> Settings.show(this))));
        Extras.addMenus(menu, this, () -> folder, builder, () -> terminal,
                c -> results.setSelectedComponent(c));
        menu.add(menu("Debug",
                action("Start Debugging", "F11", () -> debugger.start()),
                action("Toggle Breakpoint", "F4", () -> debugger.toggle()),
                action("Step Over", "F7", () -> debugger.command("-exec-next")),
                action("Step Into", "shift F7", () -> debugger.command("-exec-step")),
                action("Step Out", "control F7", () -> debugger.command("-exec-finish")),
                action("Continue", "F12", () -> debugger.command("-exec-continue")),
                action("Stop Debugging", "control F11", () -> debugger.stop())));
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
        debugger = new DebugPanel(editors, builder, () -> folder);
        bottom.addTab("Debugger", debugger);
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
        debugger.stop();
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
