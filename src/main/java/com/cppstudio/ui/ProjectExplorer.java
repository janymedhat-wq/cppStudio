package com.cppstudio.ui;

import java.awt.event.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.function.Predicate;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.tree.*;

public class ProjectExplorer extends JScrollPane {
    private final JTree tree = new JTree(new DefaultMutableTreeNode("No folder open"));
    private File root;

    private static final class Node extends DefaultMutableTreeNode {
        private boolean loaded;
        Node(File f) { super(f); }
        File file() { return (File) getUserObject(); }
        @Override public boolean isLeaf() { return !file().isDirectory(); }
        @Override public int getChildCount() {
            if (!loaded) {
                loaded = true;
                File[] files = file().listFiles();
                if (files != null) {
                    Arrays.sort(files, Comparator.comparing((File f) -> !f.isDirectory())
                            .thenComparing(f -> f.getName().toLowerCase()));
                    for (File f : files) add(new Node(f));
                }
            }
            return super.getChildCount();
        }
        @Override public String toString() { return file().getName(); }
    }

    private final Predicate<Path> inUse;

    public ProjectExplorer(Consumer<Path> open, Predicate<Path> inUse) {
        this.inUse = inUse;
        setViewportView(tree);
        tree.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { popup(e); }
            @Override public void mouseReleased(MouseEvent e) { popup(e); }
            @Override public void mouseClicked(MouseEvent e) {
                TreePath p = tree.getPathForLocation(e.getX(), e.getY());
                if (e.getClickCount() == 2 && p != null
                        && p.getLastPathComponent() instanceof Node n && n.isLeaf())
                    open.accept(n.file().toPath());
            }
        });
    }

    private void popup(MouseEvent e) {
        if (!e.isPopupTrigger() || root == null) return;
        TreePath p = tree.getPathForLocation(e.getX(), e.getY());
        if (p != null) tree.setSelectionPath(p);
        Path target = p != null && p.getLastPathComponent() instanceof Node n
                ? n.file().toPath() : root.toPath();
        Path dir = Files.isDirectory(target) ? target : target.getParent();
        JPopupMenu m = new JPopupMenu();
        m.add("New File").addActionListener(a -> {
            String name = ask("File name (e.g. utils.cpp)", "");
            if (name != null) attempt(() -> Files.createFile(dir.resolve(name)));
        });
        m.add("New Folder").addActionListener(a -> {
            String name = ask("Folder name", "");
            if (name != null) attempt(() -> Files.createDirectory(dir.resolve(name)));
        });
        if (!target.equals(root.toPath())) {
            m.add("Rename").addActionListener(a -> {
                if (busy(target)) return;
                String name = ask("New name", target.getFileName().toString());
                if (name != null) attempt(() -> Files.move(target, target.resolveSibling(name)));
            });
            m.add("Delete").addActionListener(a -> {
                if (!busy(target) && JOptionPane.showConfirmDialog(this,
                        "Permanently delete " + target.getFileName() + "?", "Delete",
                        JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
                    attempt(() -> Files.delete(target));
            });
        }
        m.show(tree, e.getX(), e.getY());
    }

    private boolean busy(Path p) {
        if (!inUse.test(p)) return false;
        JOptionPane.showMessageDialog(this, "Close its open tab first.");
        return true;
    }

    private String ask(String prompt, String initial) {
        String s = JOptionPane.showInputDialog(this, prompt, initial);
        if (s == null || s.isBlank()) return null;
        if (s.contains("/") || s.contains("\\") || s.equals(".") || s.equals("..")) {
            JOptionPane.showMessageDialog(this, "Enter a plain name, not a path.");
            return null;
        }
        return s.trim();
    }

    private interface FileOp { void run() throws IOException; }

    private void attempt(FileOp op) {
        try {
            op.run();
            refresh();
        } catch (IOException | RuntimeException ex) {
            JOptionPane.showMessageDialog(this, "That did not work (does the name already exist, "
                    + "or is the folder not empty?)\n" + ex);
        }
    }

    void setRoot(File folder) {
        root = folder;
        refresh();
    }

    void refresh() {
        if (root != null) tree.setModel(new DefaultTreeModel(new Node(root)));
    }
}
