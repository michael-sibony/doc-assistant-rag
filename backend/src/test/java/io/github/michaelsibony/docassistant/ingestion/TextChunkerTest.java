package io.github.michaelsibony.docassistant.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.michaelsibony.docassistant.ingestion.ExtractedText.Page;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TextChunkerTest {

    private static ExtractedText text(String content) {
        return new ExtractedText(DocumentFormat.TEXT, List.of(new Page(null, content)));
    }

    private static String sentences(int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(i -> "Phrase numéro " + i + " du document, assez longue pour occuper de la place.")
                .collect(Collectors.joining(" "));
    }

    @Test
    @DisplayName("Un texte court donne un seul passage")
    void shortText() {
        List<Chunk> chunks = new TextChunker(800, 150).chunk(text("Total HT : 4 300,00 €\nTVA 20 % : 860,00 €"));

        assertThat(chunks).singleElement().satisfies(c -> {
            assertThat(c.position()).isZero();
            assertThat(c.page()).isNull();
            assertThat(c.text()).isEqualTo("Total HT : 4 300,00 €\nTVA 20 % : 860,00 €");
        });
    }

    @Test
    @DisplayName("Aucun passage ne dépasse la taille maximale et aucune phrase n'est coupée")
    void respectsMaxSizeAndSentences() {
        List<Chunk> chunks = new TextChunker(300, 0).chunk(text(sentences(20)));

        assertThat(chunks).hasSizeGreaterThan(3);
        assertThat(chunks).allSatisfy(c -> {
            assertThat(c.text().length()).isLessThanOrEqualTo(300);
            assertThat(c.text()).startsWith("Phrase numéro").endsWith("place.");
        });
        assertThat(chunks).extracting(Chunk::position).containsExactlyElementsOf(
                IntStream.range(0, chunks.size()).boxed().toList());
    }

    @Test
    @DisplayName("Le passage suivant reprend la fin du précédent")
    void overlapsNeighbours() {
        List<Chunk> chunks = new TextChunker(300, 150).chunk(text(sentences(20)));

        for (int i = 1; i < chunks.size(); i++) {
            String previous = chunks.get(i - 1).text();
            String current = chunks.get(i).text();
            String lastOfPrevious = previous.substring(previous.lastIndexOf("Phrase numéro"));
            String firstOfCurrent = current.substring(0, current.indexOf('\n') > 0 ? current.indexOf('\n') : current.length());
            assertThat(current).contains(lastOfPrevious);
            assertThat(previous).contains(firstOfCurrent);
        }
    }

    @Test
    @DisplayName("Un passage ne chevauche jamais deux pages")
    void keepsPages() {
        ExtractedText pdf = new ExtractedText(DocumentFormat.PDF, List.of(
                new Page(1, "Article 1. Objet du contrat."),
                new Page(2, "   "),
                new Page(3, "Article 7. Responsabilité limitée.")));

        List<Chunk> chunks = new TextChunker(800, 150).chunk(pdf);

        assertThat(chunks).extracting(Chunk::page).containsExactly(1, 3);
        assertThat(chunks).extracting(Chunk::position).containsExactly(0, 1);
    }

    @Test
    @DisplayName("Une phrase démesurée est coupée entre deux mots")
    void splitsOversizedSentence() {
        String longSentence = "mot ".repeat(200).strip();

        List<Chunk> chunks = new TextChunker(100, 0).chunk(text(longSentence));

        assertThat(chunks).allSatisfy(c -> assertThat(c.text().length()).isLessThanOrEqualTo(100));
        assertThat(chunks.stream().map(Chunk::text).collect(Collectors.joining(" "))).isEqualTo(longSentence);
    }

    @Test
    @DisplayName("Refuse un recouvrement supérieur à la moitié du passage")
    void rejectsInvalidSettings() {
        assertThatThrownBy(() -> new TextChunker(200, 150)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TextChunker(20, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
