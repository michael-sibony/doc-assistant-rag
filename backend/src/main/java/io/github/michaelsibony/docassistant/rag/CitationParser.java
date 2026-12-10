package io.github.michaelsibony.docassistant.rag;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Relève les renvois [n] d'une réponse. Un renvoi vers un passage qui n'existe pas (un modèle
 * peut en inventer) est retiré du texte : la réponse ne cite que ce qui a été consulté.
 */
public final class CitationParser {

    private static final Pattern CITATION = Pattern.compile("(\\s*)\\[(\\d+(?:\\s*,\\s*\\d+)*)]");

    public record ParsedAnswer(String text, List<Integer> cited) {
    }

    private CitationParser() {
    }

    public static ParsedAnswer parse(String text, int passageCount) {
        Set<Integer> cited = new LinkedHashSet<>();
        Matcher matcher = CITATION.matcher(text);
        StringBuilder cleaned = new StringBuilder();
        while (matcher.find()) {
            List<String> valid = new ArrayList<>();
            for (String number : matcher.group(2).split(",")) {
                int n = Integer.parseInt(number.strip());
                if (n >= 1 && n <= passageCount) {
                    valid.add(String.valueOf(n));
                    cited.add(n);
                }
            }
            String replacement = valid.isEmpty() ? "" : matcher.group(1) + "[" + String.join(", ", valid) + "]";
            matcher.appendReplacement(cleaned, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(cleaned);
        return new ParsedAnswer(cleaned.toString().strip(), List.copyOf(cited));
    }
}
