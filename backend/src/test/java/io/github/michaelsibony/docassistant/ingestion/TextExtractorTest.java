package io.github.michaelsibony.docassistant.ingestion;

import static io.github.michaelsibony.docassistant.testing.PdfFixtures.pdf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TextExtractorTest {

    private final TextExtractor extractor = new TextExtractor();

    @Test
    @DisplayName("Extrait un PDF page par page, accents et symbole euro compris")
    void extractsPdfPages() throws IOException {
        ExtractedText text = extractor.extract("contrat.pdf", "application/pdf",
                pdf("Article 1. Durée de 12 mois.", "Prix annuel : 4 800,00 € HT."));

        assertThat(text.format()).isEqualTo(DocumentFormat.PDF);
        assertThat(text.pageCount()).isEqualTo(2);
        assertThat(text.pages()).extracting(ExtractedText.Page::number).containsExactly(1, 2);
        assertThat(text.pages().get(0).text()).contains("Article 1. Durée de 12 mois.");
        assertThat(text.pages().get(1).text()).contains("4 800,00 € HT");
    }

    @Test
    @DisplayName("Reconnaît un PDF à sa signature, même mal nommé")
    void detectsPdfByContent() throws IOException {
        assertThat(extractor.extract("export.bin", "application/octet-stream", pdf("Facture")).format())
                .isEqualTo(DocumentFormat.PDF);
    }

    @Test
    @DisplayName("Lit un fichier texte UTF-8 et retire l'indicateur d'ordre des octets")
    void readsUtf8Text() {
        String withBomAndNoBreakSpace = (char) 0xFEFF + "Échéance : 2 avril 2026\r\nTotal TTC : 5" + (char) 0x00A0 + "160,00 €";
        byte[] content = withBomAndNoBreakSpace.getBytes(StandardCharsets.UTF_8);

        ExtractedText text = extractor.extract("facture.txt", "text/plain", content);

        assertThat(text.fullText()).isEqualTo("Échéance : 2 avril 2026\nTotal TTC : 5 160,00 €");
        assertThat(text.pageCount()).isEqualTo(1);
        assertThat(text.pages().getFirst().number()).isNull();
    }

    @Test
    @DisplayName("Se rabat sur Windows-1252 quand le texte n'est pas de l'UTF-8")
    void fallsBackToWindows1252() {
        byte[] content = "Pénalités de retard : 40 €".getBytes(Charset.forName("windows-1252"));

        assertThat(extractor.extract("cgv.txt", null, content).fullText()).isEqualTo("Pénalités de retard : 40 €");
    }

    @Test
    @DisplayName("Refuse les formats non pris en charge")
    void rejectsUnsupportedFormat() {
        assertThatThrownBy(() -> extractor.extract("tableau.xlsx", "application/vnd.ms-excel", new byte[] {1, 2, 3}))
                .isInstanceOf(UnsupportedDocumentException.class);
    }

    @Test
    @DisplayName("Signale un PDF sans texte (scanné) au lieu d'indexer du vide")
    void rejectsPdfWithoutText() throws IOException {
        byte[] scanned = pdf((String) null);

        assertThatThrownBy(() -> extractor.extract("scan.pdf", "application/pdf", scanned))
                .isInstanceOf(UnreadableDocumentException.class)
                .hasMessageContaining("OCR");
    }

    @Test
    @DisplayName("Signale un PDF corrompu")
    void rejectsCorruptedPdf() {
        byte[] corrupted = "%PDF-1.7 ceci n'est pas un PDF".getBytes(StandardCharsets.US_ASCII);

        assertThatThrownBy(() -> extractor.extract("abime.pdf", "application/pdf", corrupted))
                .isInstanceOf(UnreadableDocumentException.class);
    }
}
