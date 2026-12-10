package io.github.michaelsibony.docassistant.ingestion;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Découpe un texte en segments : une ligne courte (une ligne de facture) ou une phrase.
 *
 * <p>Les lignes coupées par la mise en page d'un PDF sont d'abord recollées : une ligne qui ne
 * finit pas par une ponctuation et qui est suivie d'une ligne commençant par une minuscule
 * appartient à la même phrase.
 */
public final class Sentences {

    private static final Pattern WHITESPACE = Pattern.compile("[ \\t]+");
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?])\\s+(?=[\\p{Lu}\\d«(])");

    private Sentences() {
    }

    public static List<String> split(String text) {
        List<String> segments = new ArrayList<>();
        for (String line : reflow(text)) {
            for (String sentence : SENTENCE_END.split(line)) {
                String stripped = sentence.strip();
                if (!stripped.isEmpty()) {
                    segments.add(stripped);
                }
            }
        }
        return segments;
    }

    private static List<String> reflow(String text) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String raw : text.split("\\R")) {
            String line = WHITESPACE.matcher(raw).replaceAll(" ").strip();
            if (line.isEmpty()) {
                flush(lines, current);
                continue;
            }
            boolean continuation = !current.isEmpty()
                    && !endsWithPunctuation(current)
                    && Character.isLowerCase(line.codePointAt(0));
            if (continuation) {
                current.append(' ').append(line);
            } else {
                flush(lines, current);
                current.append(line);
            }
        }
        flush(lines, current);
        return lines;
    }

    private static boolean endsWithPunctuation(CharSequence text) {
        char last = text.charAt(text.length() - 1);
        return ".!?:;".indexOf(last) >= 0;
    }

    private static void flush(List<String> lines, StringBuilder current) {
        if (!current.isEmpty()) {
            lines.add(current.toString());
            current.setLength(0);
        }
    }
}
