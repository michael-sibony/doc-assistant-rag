package io.github.michaelsibony.docassistant.store;

import io.github.michaelsibony.docassistant.document.Document;
import io.github.michaelsibony.docassistant.document.DocumentType;
import io.github.michaelsibony.docassistant.document.DuplicateDocumentException;
import io.github.michaelsibony.docassistant.document.Passage;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Stockage des documents et de leurs passages vectorisés.
 *
 * <p>Deux implémentations respectent ce contrat, vérifié par la même suite de tests
 * ({@code DocumentStoreContract}) : PostgreSQL + pgvector en exploitation, la mémoire
 * pour développer sans base de données.
 */
public interface DocumentStore {

    /**
     * Enregistre le document et ses passages en une seule opération.
     *
     * @throws DuplicateDocumentException si un document de même empreinte existe déjà
     */
    Document save(Document document, List<EmbeddedChunk> chunks);

    Optional<Document> findById(UUID id);

    boolean existsByContentHash(String contentHash);

    /** Les documents du plus récent au plus ancien. */
    List<Document> findAll();

    long count();

    /** Supprime le document et ses passages ; {@code false} s'il n'existait pas. */
    boolean delete(UUID id);

    Optional<Passage> findPassage(UUID documentId, int position);

    /**
     * Les passages les plus proches du vecteur de la question, du plus proche au moins proche.
     *
     * @param type filtre facultatif sur le type de document ({@code null} : tous)
     */
    List<ScoredPassage> search(float[] query, int limit, DocumentType type);
}
