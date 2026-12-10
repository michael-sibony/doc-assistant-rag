package io.github.michaelsibony.docassistant.ingestion;

import java.util.ArrayList;
import java.util.List;

/**
 * Découpe le texte en passages d'au plus {@code maxChars} caractères, en respectant les
 * frontières de phrases et de lignes, avec un recouvrement entre passages voisins pour
 * qu'une information à cheval sur deux passages reste trouvable.
 *
 * <p>Un passage ne chevauche jamais deux pages : la page citée dans une réponse est exacte.
 */
public final class TextChunker {

    private final int maxChars;
    private final int overlapChars;

    public TextChunker(int maxChars, int overlapChars) {
        if (maxChars < 50) {
            throw new IllegalArgumentException("Un passage doit pouvoir contenir au moins 50 caractères");
        }
        if (overlapChars < 0 || overlapChars * 2 > maxChars) {
            throw new IllegalArgumentException("Le recouvrement doit être compris entre 0 et la moitié de la taille");
        }
        this.maxChars = maxChars;
        this.overlapChars = overlapChars;
    }

    public List<Chunk> chunk(ExtractedText text) {
        List<Chunk> chunks = new ArrayList<>();
        for (ExtractedText.Page page : text.pages()) {
            List<String> current = new ArrayList<>();
            int length = 0;
            for (String unit : units(page.text())) {
                if (!current.isEmpty() && length + 1 + unit.length() > maxChars) {
                    chunks.add(new Chunk(chunks.size(), page.number(), String.join("\n", current)));
                    current = overlapTail(current, unit.length());
                    length = joinedLength(current);
                }
                length += (current.isEmpty() ? 0 : 1) + unit.length();
                current.add(unit);
            }
            if (!current.isEmpty()) {
                chunks.add(new Chunk(chunks.size(), page.number(), String.join("\n", current)));
            }
        }
        return chunks;
    }

    private List<String> units(String text) {
        List<String> units = new ArrayList<>();
        for (String sentence : Sentences.split(text)) {
            if (sentence.length() <= maxChars) {
                units.add(sentence);
            } else {
                units.addAll(splitLong(sentence));
            }
        }
        return units;
    }

    /** Une phrase plus longue qu'un passage est coupée entre deux mots, ou en dur pour un mot démesuré. */
    private List<String> splitLong(String sentence) {
        List<String> pieces = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : sentence.split(" ")) {
            if (!current.isEmpty() && current.length() + 1 + word.length() > maxChars) {
                pieces.add(current.toString());
                current.setLength(0);
            }
            while (word.length() > maxChars) {
                pieces.add(word.substring(0, maxChars));
                word = word.substring(maxChars);
            }
            if (!current.isEmpty()) {
                current.append(' ');
            }
            current.append(word);
        }
        if (!current.isEmpty()) {
            pieces.add(current.toString());
        }
        return pieces;
    }

    /** Les derniers segments du passage précédent, tant qu'ils tiennent dans le recouvrement. */
    private List<String> overlapTail(List<String> previous, int nextLength) {
        List<String> tail = new ArrayList<>();
        int length = 0;
        for (int i = previous.size() - 1; i >= 0; i--) {
            int candidate = length + previous.get(i).length() + (tail.isEmpty() ? 0 : 1);
            if (candidate > overlapChars || candidate + 1 + nextLength > maxChars) {
                break;
            }
            tail.addFirst(previous.get(i));
            length = candidate;
        }
        return tail;
    }

    private static int joinedLength(List<String> parts) {
        return parts.isEmpty() ? 0 : parts.stream().mapToInt(String::length).sum() + parts.size() - 1;
    }
}
