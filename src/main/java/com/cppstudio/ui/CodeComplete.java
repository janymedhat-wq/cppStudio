package com.cppstudio.ui;

import java.awt.event.*;
import java.util.*;
import java.util.regex.Pattern;
import javax.swing.text.BadLocationException;
import javax.swing.text.JTextComponent;
import org.fife.ui.autocomplete.*;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;

final class CodeComplete {
    private static final String WORDS = "alignas auto bool break case catch char class const constexpr "
            + "continue default delete double else enum explicit false float for friend if inline int long "
            + "namespace new noexcept nullptr operator override private protected public return short signed "
            + "sizeof static struct switch template this throw true try typedef typename unsigned using "
            + "virtual void volatile while std string vector map unordered_map set pair queue stack deque "
            + "array sort reverse getline to_string endl max min abs sqrt pow swap make_pair unique_ptr "
            + "make_unique shared_ptr printf scanf malloc free strlen strcpy strcmp";
    private static final String MEMBERS = "size() length() empty() clear() begin() end() front() back() "
            + "top() pop() pop_back() pop_front() push( push_back( push_front( emplace_back( insert( "
            + "erase( find( count( at( substr( append( resize( reserve( c_str() first second";
    private static final Pattern NAME = Pattern.compile("[A-Za-z_]\\w{2,}");

    static void install(RSyntaxTextArea area) {
        DefaultCompletionProvider provider = new DefaultCompletionProvider() {
            @Override public boolean isAutoActivateOkay(JTextComponent c) {
                String line = lineBeforeCaret(c);
                if (line.contains("//") || line.chars().filter(x -> x == '"').count() % 2 == 1) return false;
                return line.matches(".*([A-Za-z_]\\w|[A-Za-z_\\])]\\.|->)$");
            }

            @Override protected List<Completion> getCompletionsImpl(JTextComponent c) {
                String prefix = getAlreadyEnteredText(c);
                String line = lineBeforeCaret(c);
                String before = line.substring(0, Math.max(0, line.length() - prefix.length()));
                boolean member = before.matches(".*([A-Za-z_\\])]\\.|->)$");
                if (prefix.isEmpty() && !member) return new ArrayList<>();

                List<Completion> list = new ArrayList<>();
                Set<String> seen = new HashSet<>();
                if (member) {
                    for (String m : MEMBERS.split(" "))
                        if (m.startsWith(prefix) && seen.add(m.replaceAll("\\W", "")))
                            list.add(new BasicCompletion(this, m, "member"));
                } else {
                    for (Completion x : super.getCompletionsImpl(c))
                        if (seen.add(x.getInputText())) list.add(x);
                }
                var found = NAME.matcher(c.getText());
                while (found.find()) {
                    String w = found.group();
                    if (w.startsWith(prefix) && !w.equals(prefix) && seen.add(w))
                        list.add(new BasicCompletion(this, w));
                }
                // a fully typed word needs no popup, so Enter starts a new line
                for (Completion x : list)
                    if (x.getInputText().equals(prefix)) return new ArrayList<>();
                return list;
            }
        };
        provider.setAutoActivationRules(true, ".>");
        for (String w : WORDS.split(" ")) provider.addCompletion(new BasicCompletion(provider, w));
        snippet(provider, "main", "int main() {\n    \n    return 0;\n}", "main function");
        snippet(provider, "fori", "for (int i = 0; i < n; i++) {\n    \n}", "for loop");
        snippet(provider, "whilel", "while (true) {\n    \n}", "while loop");
        snippet(provider, "cout", "std::cout << ", "print");
        snippet(provider, "cin", "std::cin >> ", "read");
        snippet(provider, "inc", "#include <iostream>", "C++ include");
        snippet(provider, "incc", "#include <stdio.h>", "C include");

        AutoCompletion ac = new AutoCompletion(provider);
        ac.setAutoActivationEnabled(true);
        ac.setAutoActivationDelay(150);
        ac.setAutoCompleteSingleChoices(false);
        ac.setShowDescWindow(false);
        ac.setChoicesWindowSize(340, 220);
        ac.install(area);
        area.addKeyListener(pairs(area));
    }

    private static String lineBeforeCaret(JTextComponent c) {
        try {
            var root = c.getDocument().getDefaultRootElement();
            int caret = c.getCaretPosition();
            int start = root.getElement(root.getElementIndex(caret)).getStartOffset();
            return c.getText(start, caret - start);
        } catch (BadLocationException e) {
            return "";
        }
    }

    /** Closes brackets and quotes, types over them, and deletes empty pairs together. */
    private static KeyListener pairs(RSyntaxTextArea a) {
        return new KeyAdapter() {
            private char at(int i) {
                try {
                    return i >= 0 && i < a.getDocument().getLength() ? a.getText(i, 1).charAt(0) : 0;
                } catch (BadLocationException e) {
                    return 0;
                }
            }

            @Override public void keyTyped(KeyEvent e) {
                if (e.isConsumed() || e.isControlDown() || !a.isEditable()) return;
                char c = e.getKeyChar();
                int pos = a.getCaretPosition();
                boolean selected = a.getSelectedText() != null;
                if (!selected && ")]\"'".indexOf(c) >= 0 && at(pos) == c && at(pos - 1) != '\\') {
                    a.setCaretPosition(pos + 1);
                    e.consume();
                    return;
                }
                int open = "([\"'".indexOf(c);
                if (open < 0) return;
                boolean quote = c == '"' || c == '\'';
                if (!selected && quote && (Character.isLetterOrDigit(at(pos - 1)) || at(pos - 1) == '\\')) return;
                if (!selected && Character.isLetterOrDigit(at(pos))) return;
                String text = selected ? a.getSelectedText() : "";
                int start = a.getSelectionStart();
                a.replaceSelection(c + text + ")]\"'".charAt(open));
                a.setCaretPosition(start + 1 + text.length());
                e.consume();
            }

            @Override public void keyPressed(KeyEvent e) {
                if (e.isConsumed() || e.getKeyCode() != KeyEvent.VK_BACK_SPACE
                        || a.getSelectedText() != null) return;
                int pos = a.getCaretPosition();
                int open = "([\"'".indexOf(at(pos - 1));
                if (open >= 0 && at(pos) == ")]\"'".charAt(open)) {
                    a.replaceRange("", pos - 1, pos + 1);
                    e.consume();
                }
            }
        };
    }

    private static void snippet(DefaultCompletionProvider p, String key, String text, String label) {
        p.addCompletion(new ShorthandCompletion(p, key, text, label));
    }
}
