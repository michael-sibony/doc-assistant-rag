package io.github.michaelsibony.docassistant.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.michaelsibony.docassistant.document.Document;
import io.github.michaelsibony.docassistant.document.DocumentType;
import io.github.michaelsibony.docassistant.document.DuplicateDocumentException;
import io.github.michaelsibony.docassistant.ingestion.Chunk;
import io.github.michaelsibony.docassistant.llm.HashingEmbedder;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Le contrat de {@link DocumentStore}, joué contre chaque implémentation : la mémoire
 * ({@code InMemoryDocumentStoreTest}) et PostgreSQL + pgvector ({@code PgVectorDocumentStoreIT}).
 */
abstract class DocumentStoreContract {

    private static final Instant T0 = Instant.parse("2026-03-01T09:00:00Z");

    private final HashingEmbedder embedder = new HashingEmbedder(384);

    protected abstract DocumentStore store();

    private Document document(String title, DocumentType type, String hash, Instant createdAt) {
        return new Document(UUID.randomUUID(), title, type, title + ".txt", "text/plain", 1234, 1, 0,
                hash.repeat(64).substring(0, 64), createdAt);
    }

    private EmbeddedChunk chunk(int position, Integer page, String text) {
        return new EmbeddedChunk(new Chunk(position, page, text), embedder.embed(text));
    }

    private Document saveContract() {
        return store().save(document("Contrat de maintenance", DocumentType.CONTRACT, "a", T0), List.of(
                chunk(0, 1, "Le contrat prend effet le 1er janvier 2026 pour une durée de 12 mois."),
                chunk(1, 2, "Chaque partie peut résilier le contrat en respectant un préavis de 3 mois.")));
    }

    private Document saveInvoice() {
        return store().save(document("Facture F-2026-0142", DocumentType.INVOICE, "b", T0.plusSeconds(60)), List.of(
                chunk(0, null, "Total HT : 4 300,00 €. TVA 20 % : 860,00 €. Total TTC : 5 160,00 €.")));
    }

    @Test
    @DisplayName("Enregistre un document avec ses passages et le relit à l'identique")
    void saveAndFind() {
        Document saved = saveContract();

        assertThat(saved.passageCount()).isEqualTo(2);
        assertThat(store().findById(saved.id())).contains(saved);
        assertThat(store().count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Liste du plus récent au plus ancien")
    void newestFirst() {
        Document contract = saveContract();
        Document invoice = saveInvoice();

        assertThat(store().findAll()).extracting(Document::id).containsExactly(invoice.id(), contract.id());
    }

    @Test
    @DisplayName("Refuse un second document de même empreinte")
    void rejectsDuplicateHash() {
        Document contract = saveContract();
        assertThat(store().existsByContentHash(contract.contentHash())).isTrue();

        Document copy = document("Copie", DocumentType.CONTRACT, "a", T0.plusSeconds(5));
        assertThatThrownBy(() -> store().save(copy, List.of(chunk(0, null, "Copie du contrat."))))
                .isInstanceOf(DuplicateDocumentException.class);
    }

    @Test
    @DisplayName("Classe les passages du plus proche au moins proche de la question")
    void searchRanksBySimilarity() {
        saveContract();
        saveInvoice();

        List<ScoredPassage> results = store().search(embedder.embed("préavis pour résilier le contrat"), 10, null);

        assertThat(results).hasSize(3);
        assertThat(results.getFirst().passage().content()).contains("préavis de 3 mois");
        assertThat(results.getFirst().passage().page()).isEqualTo(2);
        assertThat(results.getFirst().documentTitle()).isEqualTo("Contrat de maintenance");
        assertThat(results).extracting(ScoredPassage::score).isSortedAccordingTo((a, b) -> Double.compare(b, a));
        assertThat(results.getFirst().score()).isBetween(0.3, 1.0);
    }

    @Test
    @DisplayName("Respecte la limite et le filtre par type de document")
    void searchLimitAndTypeFilter() {
        saveContract();
        saveInvoice();
        float[] query = embedder.embed("montant total de la facture");

        assertThat(store().search(query, 1, null)).hasSize(1);
        assertThat(store().search(query, 10, DocumentType.CONTRACT))
                .hasSize(2)
                .allSatisfy(p -> assertThat(p.documentType()).isEqualTo(DocumentType.CONTRACT));
    }

    @Test
    @DisplayName("Retrouve un passage par sa position")
    void findPassage() {
        Document contract = saveContract();

        assertThat(store().findPassage(contract.id(), 1)).hasValueSatisfying(p -> {
            assertThat(p.documentId()).isEqualTo(contract.id());
            assertThat(p.page()).isEqualTo(2);
            assertThat(p.content()).contains("préavis");
        });
        assertThat(store().findPassage(contract.id(), 9)).isEmpty();
    }

    @Test
    @DisplayName("La suppression emporte les passages ; supprimer un inconnu renvoie faux")
    void deleteCascades() {
        Document contract = saveContract();
        Document invoice = saveInvoice();

        assertThat(store().delete(contract.id())).isTrue();
        assertThat(store().delete(UUID.randomUUID())).isFalse();

        assertThat(store().findById(contract.id())).isEmpty();
        assertThat(store().findPassage(contract.id(), 0)).isEmpty();
        assertThat(store().search(embedder.embed("préavis contrat"), 10, null))
                .allSatisfy(p -> assertThat(p.passage().documentId()).isEqualTo(invoice.id()));
    }
}
