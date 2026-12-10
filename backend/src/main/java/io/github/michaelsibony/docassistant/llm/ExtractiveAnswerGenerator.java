package io.github.michaelsibony.docassistant.llm;

import io.github.michaelsibony.docassistant.ingestion.Sentences;
import io.github.michaelsibony.docassistant.store.ScoredPassage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Réponse extractive, sans modèle de langage : elle recopie les phrases des passages qui
 * répondent le mieux à la question, chacune suivie du numéro de son passage.
 *
 * <p>Score d'une phrase : deux points par terme de la question qu'elle contient (hors termes
 * du titre du document, qui ont servi à trouver le document mais pas la réponse), deux points
 * si elle contient ce que la question demande (un montant, une date ou une durée), un point
 * pour une ligne de total quand on demande un montant, et un point par terme commun entre la
 * question et le titre du document (la facture F-2026-0142 l'emporte sur la F-2026-0157 quand
 * c'est elle qui est nommée). Les phrases à au moins 90 % du meilleur score sont gardées, trois
 * au plus. Rien n'est inventé : chaque mot vient d'un document.
 */
public final class ExtractiveAnswerGenerator implements AnswerGenerator {

    static final int MAX_SENTENCES = 3;
    static final double KEEP_RATIO = 0.9;

    private static final Pattern AMOUNT_QUESTION = Pattern.compile(
            "\\b(montant|montants|combien|prix|cout|couts|tarif|total|payer|reste|taux|penalite|penalites"
                    + "|indemnite|remise|escompte|acompte|tva|ht|ttc)\\b");
    private static final Pattern TIME_QUESTION = Pattern.compile(
            "\\b(quand|date|dates|echeance|delai|delais|duree|preavis|jusqu|temps)\\b");
    private static final Pattern AMOUNT = Pattern.compile(
            "\\d[\\d .]*(,\\d+)?\\s*(€|eur\\b|euros?\\b)|\\d+(,\\d+)?\\s*%");
    private static final Pattern LIST_MARKER = Pattern.compile("^[-*•]\\s+");
    private static final Pattern DATE_OR_DURATION = Pattern.compile(
            "\\b\\d{1,2}(er)?\\s+(janvier|fevrier|mars|avril|mai|juin|juillet|aout|septembre|octobre|novembre"
                    + "|decembre)\\b|\\b\\d+\\s+(jours?|mois|ans?|annees?|heures?|semaines?)\\b");

    private record Candidate(String sentence, int citation, double score, int rank, int index) {
    }

    @Override
    public Generation generate(String question, List<ScoredPassage> passages) {
        String foldedQuestion = TextNormalizer.fold(question);
        boolean wantsAmount = AMOUNT_QUESTION.matcher(foldedQuestion).find();
        boolean wantsTime = TIME_QUESTION.matcher(foldedQuestion).find();
        Set<String> questionTerms = new LinkedHashSet<>(TextNormalizer.terms(question));

        List<Candidate> candidates = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int rank = 0; rank < passages.size(); rank++) {
            ScoredPassage passage = passages.get(rank);
            List<String> titleTerms = TextNormalizer.terms(passage.documentTitle());
            Set<String> focus = focusTerms(questionTerms, titleTerms);
            long titleMatch = questionTerms.stream().filter(titleTerms::contains).count();
            String foldedTitle = TextNormalizer.fold(passage.documentTitle());
            List<String> sentences = Sentences.split(passage.passage().content());
            for (int index = 0; index < sentences.size(); index++) {
                String sentence = sentences.get(index);
                String folded = TextNormalizer.fold(sentence);
                // Les passages voisins se recouvrent : une phrase n'est retenue qu'une fois.
                if (folded.equals(foldedTitle) || !seen.add(folded)) {
                    continue;
                }
                Set<String> sentenceTerms = new HashSet<>(TextNormalizer.terms(sentence));
                long overlap = focus.stream().filter(sentenceTerms::contains).count();
                boolean answersIntent = (wantsAmount && AMOUNT.matcher(folded).find())
                        || (wantsTime && DATE_OR_DURATION.matcher(folded).find());
                // Sans terme commun, une phrase n'est admise que si elle répond au type de question
                // et vient du passage le plus proche : on ne pioche pas un montant au hasard.
                if (overlap == 0 && !(answersIntent && rank == 0)) {
                    continue;
                }
                double score = overlap * 2.0
                        + (answersIntent ? 2 : 0)
                        + (wantsAmount && sentenceTerms.contains("total") ? 1 : 0)
                        + titleMatch;
                candidates.add(new Candidate(sentence, rank + 1, score, rank, index));
            }
        }
        if (candidates.isEmpty()) {
            return new Generation.NoAnswer();
        }
        candidates.sort(Comparator.comparingDouble(Candidate::score).reversed()
                .thenComparingInt(Candidate::rank)
                .thenComparingInt(Candidate::index));
        double best = candidates.getFirst().score();
        List<String> lines = candidates.stream()
                .filter(c -> c.score() >= best * KEEP_RATIO)
                .limit(MAX_SENTENCES)
                .map(c -> LIST_MARKER.matcher(c.sentence()).replaceFirst("") + " [" + c.citation() + "]")
                .toList();
        return new Generation.Text(String.join("\n", lines));
    }

    private static Set<String> focusTerms(Set<String> questionTerms, List<String> titleTerms) {
        Set<String> focus = new LinkedHashSet<>(questionTerms);
        focus.removeAll(titleTerms);
        return focus.isEmpty() ? questionTerms : focus;
    }

    @Override
    public String name() {
        return "extractif-local";
    }
}
