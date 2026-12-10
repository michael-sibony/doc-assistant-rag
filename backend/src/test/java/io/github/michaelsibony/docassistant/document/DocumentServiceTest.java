package io.github.michaelsibony.docassistant.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.michaelsibony.docassistant.ingestion.TextChunker;
import io.github.michaelsibony.docassistant.ingestion.TextExtractor;
import io.github.michaelsibony.docassistant.ingestion.UnreadableDocumentException;
import io.github.michaelsibony.docassistant.llm.HashingEmbedder;
import io.github.michaelsibony.docassistant.store.InMemoryDocumentStore;
import io.github.michaelsibony.docassistant.testing.PdfFixtures;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Le service avec ses vrais collaborateurs : extraction, découpage, vectorisation, stockage en mémoire. */
class DocumentServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private final InMemoryDocumentStore store = new InMemoryDocumentStore();
    private final DocumentService service = new DocumentService(store, new TextExtractor(), new TextChunker(800, 150),
            new HashingEmbedder(384), Clock.fixed(NOW, ZoneOffset.UTC));

    private static DocumentService.UploadedFile text(String name, String content) {
        return new DocumentService.UploadedFile(name, "text/plain", content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Indexe un fichier texte : titre tiré de la première ligne, type deviné, passages créés")
    void ingestsText() {
        Document document = service.ingest(text("f-2026-0142.txt",
                "Facture F-2026-0142 de Menuiserie Exemple\n\nTotal TTC : 5 160,00 €"), null, null);

        assertThat(document.title()).isEqualTo("Facture F-2026-0142 de Menuiserie Exemple");
        assertThat(document.type()).isEqualTo(DocumentType.INVOICE);
        assertThat(document.mediaType()).isEqualTo("text/plain");
        assertThat(document.pageCount()).isEqualTo(1);
        assertThat(document.passageCount()).isEqualTo(1);
        assertThat(document.createdAt()).isEqualTo(NOW);
        assertThat(document.contentHash()).hasSize(64);
        assertThat(store.findPassage(document.id(), 0)).isPresent();
    }

    @Test
    @DisplayName("Respecte le titre et le type fournis par l'utilisateur")
    void explicitTitleAndType() {
        Document document = service.ingest(text("note.txt", "Facture à vérifier avec le comptable."),
                DocumentType.OTHER, "  Note interne  ");

        assertThat(document.title()).isEqualTo("Note interne");
        assertThat(document.type()).isEqualTo(DocumentType.OTHER);
    }

    @Test
    @DisplayName("Indexe un PDF de plusieurs pages en gardant la page de chaque passage")
    void ingestsPdf() throws IOException {
        byte[] pdf = PdfFixtures.pdf(
                "Contrat de prestation. Article 1.", "Article 2. Préavis de 2 mois.");

        Document document = service.ingest(new DocumentService.UploadedFile("contrat.pdf", "application/pdf", pdf),
                null, null);

        assertThat(document.type()).isEqualTo(DocumentType.CONTRACT);
        assertThat(document.mediaType()).isEqualTo("application/pdf");
        assertThat(document.pageCount()).isEqualTo(2);
        assertThat(store.findPassage(document.id(), 1)).hasValueSatisfying(p -> assertThat(p.page()).isEqualTo(2));
    }

    @Test
    @DisplayName("Refuse le même fichier déposé deux fois")
    void rejectsDuplicate() {
        service.ingest(text("cgv.txt", "Conditions générales de vente"), null, null);

        assertThatThrownBy(() -> service.ingest(text("copie-cgv.txt", "Conditions générales de vente"), null, null))
                .isInstanceOf(DuplicateDocumentException.class)
                .hasMessageContaining("copie-cgv.txt");
    }

    @Test
    @DisplayName("Refuse un fichier vide")
    void rejectsEmptyFile() {
        assertThatThrownBy(() -> service.ingest(text("vide.txt", ""), null, null))
                .isInstanceOf(UnreadableDocumentException.class);
    }

    @Test
    @DisplayName("Ne garde que le nom du fichier, jamais le chemin envoyé par le navigateur")
    void stripsClientPath() {
        assertThat(DocumentService.safeFileName("C:\\Users\\compta\\facture.pdf")).isEqualTo("facture.pdf");
        assertThat(DocumentService.safeFileName("../../etc/passwd")).isEqualTo("passwd");
        assertThat(DocumentService.safeFileName(null)).isEqualTo("document");
    }

    @Test
    @DisplayName("Signale un document ou un passage inconnu")
    void unknownDocument() {
        UUID unknown = UUID.randomUUID();

        assertThatThrownBy(() -> service.get(unknown)).isInstanceOf(DocumentNotFoundException.class);
        assertThatThrownBy(() -> service.delete(unknown)).isInstanceOf(DocumentNotFoundException.class);
    }
}
