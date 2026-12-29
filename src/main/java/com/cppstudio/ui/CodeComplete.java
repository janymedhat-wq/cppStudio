package com.cppstudio.ui;

import java.util.*;
import java.util.regex.Pattern;
import javax.swing.text.JTextComponent;
import org.fife.ui.autocomplete.*;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;

final class CodeComplete {
    private static final String WORDS = "alignas auto bool break case catch char class const constexpr "
            + "continue default delete double else enum explicit false float for friend if inline int long "
            + "namespace new noexcept nullptr operator override private protected public return short signed "
            + "sizeof static struct switch template this throw true try typedef typename unsigned using "
            + "virtual void volatile while std string vector map unordered_map set pair queue stack deque "
            + "array sort reverse find push_back emplace_back size begin end empty clear insert erase "
            + "getline to_string endl max min abs sqrt pow swap make_pair unique_ptr make_unique shared_ptr";
    private static final Pattern NAME = Pattern.compile("[A-Za-z_]\\w{2,}");

    static void install(RSyntaxTextArea area) {
        DefaultCompletionProvider provider = new DefaultCompletionProvider() {
            @Override protected List<Completion> getCompletionsImpl(JTextComponent c) {
                List<Completion> list = new ArrayList<>(super.getCompletionsImpl(c));
                String prefix = getAlreadyEnteredText(c);
                if (prefix.isEmpty()) return list;
                Set<String> seen = new HashSet<>();
                for (Completion x : list) seen.add(x.getInputText());
                var m = NAME.matcher(c.getText());
                while (m.find()) {
                    String w = m.group();
                    if (w.startsWith(prefix) && !w.equals(prefix) && seen.add(w))
                        list.add(new BasicCompletion(this, w));
                }
                return list;
            }
        };
        provider.setAutoActivationRules(true, null);
        for (String w : WORDS.split(" ")) provider.addCompletion(new BasicCompletion(provider, w));
        snippet(provider, "main", "int main() {\n    \n    return 0;\n}");
        snippet(provider, "fori", "for (int i = 0; i < n; i++) {\n    \n}");
        snippet(provider, "cout", "std::cout << ");
        snippet(provider, "cin", "std::cin >> ");
        snippet(provider, "inc", "#include <iostream>");

        AutoCompletion ac = new AutoCompletion(provider);
        ac.setAutoActivationEnabled(true);
        ac.setAutoActivationDelay(250);
        ac.setAutoCompleteSingleChoices(false);
        ac.install(area);
    }

    private static void snippet(DefaultCompletionProvider p, String key, String text) {
        p.addCompletion(new ShorthandCompletion(p, key, text, "snippet"));
    }
}
