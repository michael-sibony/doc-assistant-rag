package io.github.michaelsibony.docassistant.rag;

import io.github.michaelsibony.docassistant.config.AppProperties;
import io.github.michaelsibony.docassistant.llm.AnswerGenerator;
import io.github.michaelsibony.docassistant.llm.Embedder;
import io.github.michaelsibony.docassistant.llm.Generation;
import io.github.michaelsibony.docassistant.llm.TextNormalizer;
import io.github.michaelsibony.docassistant.llm.Vectors;
import io.github.michaelsibony.docassistant.store.DocumentStore;
import io.github.michaelsibony.docassistant.store.ScoredPassage;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;

/**
 * Le circuit d'une question : vectorisation, recherche des passages proches, seuil de
 * pertinence, génération, contrôle des citations.
 *
 * <p>Deux garde-fous contre les réponses inventées : sans passage au-dessus du seuil, le
 * générateur n'est même pas appelé ; et une réponse ne peut citer que les passages consultés.
 *
 * <p>Les embeddings retrouvent mal une référence exacte (« F-2026-0142 » ressemble beaucoup à
 * « F-2026-0157 »). La recherche ramène donc trois fois plus de candidats que nécessaire, puis
 * les reclasse en ajoutant un bonus par terme de la question présent dans le titre du document.
 */
@Service
public class RagService {

    static final int MAX_TOP_K = 10;
    static final int CANDIDATE_FACTOR = 3;
    static final double TITLE_BONUS = 0.05;

    private final DocumentStore store;
    private final Embedder embedder;
    private final AnswerGenerator generator;
    private final AppProperties.Rag settings;

    public RagService(DocumentStore store, Embedder embedder, AnswerGenerator generator, AppProperties properties) {
        this.store = store;
        this.embedder = embedder;
        this.generator = generator;
        this.settings = properties.rag();
    }

    public Answer ask(Question question) {
        float[] query = embedder.embed(question.text());
        if (Vectors.isZero(query)) {
            return new Answer.NotFound("La question ne contient aucun terme exploitable.", List.of(), generator.name());
        }
        int topK = question.topK() == null ? settings.topK() : Math.clamp(question.topK(), 1, MAX_TOP_K);
        Set<String> questionTerms = new HashSet<>(TextNormalizer.terms(question.text()));
        List<ScoredPassage> passages = store.search(query, topK * CANDIDATE_FACTOR, question.documentType()).stream()
                .filter(p -> p.score() >= settings.minScore())
                .sorted(Comparator.comparingDouble((ScoredPassage p) -> rankingScore(p, questionTerms)).reversed())
                .limit(topK)
                .toList();
        if (passages.isEmpty()) {
            return new Answer.NotFound("Aucun passage des documents ne correspond à la question.",
                    List.of(), generator.name());
        }
        return switch (generator.generate(question.text(), passages)) {
            case Generation.Text(String content) -> {
                CitationParser.ParsedAnswer parsed = CitationParser.parse(content, passages.size());
                yield new Answer.Answered(parsed.text(), sources(passages, parsed.cited()), generator.name());
            }
            case Generation.NoAnswer() -> new Answer.NotFound(
                    "Les passages consultés ne contiennent pas la réponse.",
                    sources(passages, List.of()), generator.name());
        };
    }

    /** Similarité cosinus, plus un bonus par terme de la question présent dans le titre du document. */
    static double rankingScore(ScoredPassage passage, Set<String> questionTerms) {
        long titleMatches = new HashSet<>(TextNormalizer.terms(passage.documentTitle())).stream()
                .filter(questionTerms::contains)
                .count();
        return passage.score() + TITLE_BONUS * titleMatches;
    }

    private static List<Source> sources(List<ScoredPassage> passages, List<Integer> cited) {
        return IntStream.range(0, passages.size())
                .mapToObj(i -> {
                    ScoredPassage p = passages.get(i);
                    return new Source(i + 1, p.passage().documentId(), p.documentTitle(), p.documentType(),
                            p.passage().position(), p.passage().page(), p.passage().content(),
                            Math.round(p.score() * 1000) / 1000.0, cited.contains(i + 1));
                })
                .toList();
    }
}
