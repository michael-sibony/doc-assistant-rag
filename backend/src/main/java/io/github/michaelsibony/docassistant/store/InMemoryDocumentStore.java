package io.github.michaelsibony.docassistant.store;

import io.github.michaelsibony.docassistant.document.Document;
import io.github.michaelsibony.docassistant.document.DocumentType;
import io.github.michaelsibony.docassistant.document.DuplicateDocumentException;
import io.github.michaelsibony.docassistant.document.Passage;
import io.github.michaelsibony.docassistant.llm.Vectors;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Stockage en mémoire, recherche exhaustive par similarité cosinus. Pour le développement
 * sans base de données (profil {@code memory}) ; les données disparaissent à l'arrêt.
 */
@Component
@ConditionalOnProperty(name = "app.store", havingValue = "memory")
public class InMemoryDocumentStore implements DocumentStore {

    static final Comparator<Document> NEWEST_FIRST =
            Comparator.comparing(Document::createdAt).reversed().thenComparing(Document::title);

    private record StoredPassage(Passage passage, float[] embedding) {
    }

    private record Entry(Document document, List<StoredPassage> passages) {
    }

    private final Map<UUID, Entry> entries = new ConcurrentHashMap<>();

    @Override
    public synchronized Document save(Document document, List<EmbeddedChunk> chunks) {
        if (existsByContentHash(document.contentHash())) {
            throw new DuplicateDocumentException(document.fileName());
        }
        List<StoredPassage> passages = chunks.stream()
                .map(c -> new StoredPassage(
                        new Passage(UUID.randomUUID(), document.id(), c.chunk().position(), c.chunk().page(),
                                c.chunk().text()),
                        c.embedding().clone()))
                .toList();
        Document saved = document.withPassageCount(passages.size());
        entries.put(saved.id(), new Entry(saved, passages));
        return saved;
    }

    @Override
    public Optional<Document> findById(UUID id) {
        return Optional.ofNullable(entries.get(id)).map(Entry::document);
    }

    @Override
    public boolean existsByContentHash(String contentHash) {
        return entries.values().stream().anyMatch(e -> e.document().contentHash().equals(contentHash));
    }

    @Override
    public List<Document> findAll() {
        return entries.values().stream().map(Entry::document).sorted(NEWEST_FIRST).toList();
    }

    @Override
    public long count() {
        return entries.size();
    }

    @Override
    public boolean delete(UUID id) {
        return entries.remove(id) != null;
    }

    @Override
    public Optional<Passage> findPassage(UUID documentId, int position) {
        return Optional.ofNullable(entries.get(documentId)).stream()
                .flatMap(e -> e.passages().stream())
                .map(StoredPassage::passage)
                .filter(p -> p.position() == position)
                .findFirst();
    }

    @Override
    public List<ScoredPassage> search(float[] query, int limit, DocumentType type) {
        return entries.values().stream()
                .filter(e -> type == null || e.document().type() == type)
                .flatMap(e -> e.passages().stream().map(p -> new ScoredPassage(
                        p.passage(), e.document().title(), e.document().type(),
                        Vectors.cosine(query, p.embedding()))))
                .sorted(Comparator.comparingDouble(ScoredPassage::score).reversed()
                        .thenComparing(s -> s.passage().documentId())
                        .thenComparingInt(s -> s.passage().position()))
                .limit(limit)
                .toList();
    }
}
