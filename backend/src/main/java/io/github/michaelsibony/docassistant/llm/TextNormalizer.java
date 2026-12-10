package io.github.michaelsibony.docassistant.llm;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Normalisation du français pour la recherche lexicale : minuscules, accents retirés,
 * mots vides écartés, racine grossière (pluriel retiré, 6 premières lettres).
 *
 * <p>La même règle est réécrite en TypeScript pour la démonstration dans le navigateur
 * ({@code frontend/src/app/demo/text-normalizer.ts}). Un jeu de données partagé
 * ({@code fixtures/hashing-embedder.json}) vérifie dans les deux suites de tests que
 * les deux implémentations produisent exactement les mêmes termes et les mêmes vecteurs.
 */
public final class TextNormalizer {

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");
    private static final int STEM_LENGTH = 6;

    static final Set<String> STOP_WORDS = Set.of(
            "ai", "au", "aux", "avec", "avoir", "ca", "ce", "ceci", "cela", "ces", "cet", "cette",
            "combien", "comment", "dans", "de", "des", "du", "elle", "elles", "en", "est", "et",
            "ete", "etre", "eu", "il", "ils", "je", "la", "le", "les", "leur", "leurs", "lui", "ma",
            "mais", "me", "mes", "mon", "ne", "nos", "notre", "nous", "on", "ont", "ou", "par", "pas",
            "pour", "pourquoi", "qu", "quand", "que", "quel", "quelle", "quelles", "quels", "qui",
            "quoi", "sa", "se", "ses", "si", "son", "sont", "sur", "ta", "te", "tes", "ton", "tu",
            "un", "une", "vos", "votre", "vous");

    private TextNormalizer() {
    }

    /** Minuscules sans accents : « Échéance » devient « echeance ». */
    public static String fold(String text) {
        String lower = text.toLowerCase(Locale.ROOT).replace("œ", "oe").replace("æ", "ae");
        return MARKS.matcher(Normalizer.normalize(lower, Normalizer.Form.NFD)).replaceAll("");
    }

    /** Termes significatifs du texte, dans l'ordre, doublons compris. */
    public static List<String> terms(String text) {
        List<String> terms = new ArrayList<>();
        for (String token : NON_ALPHANUMERIC.split(fold(text))) {
            if (token.length() >= 2 && !STOP_WORDS.contains(token)) {
                terms.add(stem(token));
            }
        }
        return terms;
    }

    static String stem(String token) {
        if (token.chars().allMatch(Character::isDigit)) {
            return token;
        }
        String stem = token;
        if (stem.length() > 3 && (stem.endsWith("s") || stem.endsWith("x"))) {
            stem = stem.substring(0, stem.length() - 1);
        }
        return stem.length() > STEM_LENGTH ? stem.substring(0, STEM_LENGTH) : stem;
    }
}
