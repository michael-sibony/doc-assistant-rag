package io.github.michaelsibony.docassistant.llm;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.michaelsibony.docassistant.document.DocumentType;
import io.github.michaelsibony.docassistant.document.Passage;
import io.github.michaelsibony.docassistant.store.ScoredPassage;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ExtractiveAnswerGeneratorTest {

    private static final String INVOICE_TITLE = "Facture F-2026-0142 de Menuiserie Exemple";
    private static final String INVOICE = """
            Facture F-2026-0142 de Menuiserie Exemple
            Date d'émission : 3 mars 2026
            Total HT : 4 300,00 €
            TVA 20 % : 860,00 €
            Total TTC : 5 160,00 €
            Reste à payer : 3 660,00 €""";
    private static final String CONTRACT = """
            Chaque partie peut résilier le contrat par lettre recommandée, en respectant un préavis de 3 mois.
            En cas de manquement grave, la résiliation peut intervenir sans préavis après 15 jours.""";

    private final ExtractiveAnswerGenerator generator = new ExtractiveAnswerGenerator();

    private static ScoredPassage passage(String title, DocumentType type, String content, double score) {
        return new ScoredPassage(new Passage(UUID.randomUUID(), UUID.randomUUID(), 0, null, content), title, type, score);
    }

    private String answer(String question, ScoredPassage... passages) {
        Generation generation = generator.generate(question, List.of(passages));
        assertThat(generation).isInstanceOf(Generation.Text.class);
        return ((Generation.Text) generation).content();
    }

    @Test
    @DisplayName("Pour un montant, retient la ligne qui porte le montant demandé et la cite")
    void picksRequestedAmount() {
        String answer = answer("Quel est le montant TTC de la facture F-2026-0142 ?",
                passage(INVOICE_TITLE, DocumentType.INVOICE, INVOICE, 0.6));

        assertThat(answer).isEqualTo("Total TTC : 5 160,00 € [1]");
    }

    @Test
    @DisplayName("Numérote chaque phrase d'après le rang de son passage")
    void citesPassageRank() {
        String answer = answer("Quel est le préavis pour résilier le contrat ?",
                passage(INVOICE_TITLE, DocumentType.INVOICE, INVOICE, 0.3),
                passage("Contrat de maintenance", DocumentType.CONTRACT, CONTRACT, 0.2));

        assertThat(answer.lines()).hasSize(2).allSatisfy(line -> assertThat(line).endsWith("[2]"));
        assertThat(answer).contains("préavis de 3 mois");
    }

    @Test
    @DisplayName("Ne répète pas une phrase présente dans deux passages qui se recouvrent")
    void deduplicatesOverlap() {
        String answer = answer("Quel est le préavis pour résilier le contrat ?",
                passage("Contrat de maintenance", DocumentType.CONTRACT, CONTRACT, 0.5),
                passage("Contrat de maintenance", DocumentType.CONTRACT, CONTRACT, 0.4));

        assertThat(answer).doesNotContain("[2]");
    }

    @Test
    @DisplayName("Garde trois phrases au plus")
    void limitsSentences() {
        String manyMatches = "Le préavis est d'un mois. Le préavis est écrit. Le préavis est daté. Le préavis est signé.";

        String answer = answer("Quel préavis ?", passage("Note", DocumentType.OTHER, manyMatches, 0.5));

        assertThat(answer.lines()).hasSize(ExtractiveAnswerGenerator.MAX_SENTENCES);
    }

    @Test
    @DisplayName("Reconnaît qu'il ne sait pas quand aucune phrase ne répond")
    void noAnswer() {
        Generation generation = generator.generate("Quelle est la recette de la tarte aux pommes ?",
                List.of(passage(INVOICE_TITLE, DocumentType.INVOICE, INVOICE, 0.2)));

        assertThat(generation).isInstanceOf(Generation.NoAnswer.class);
    }
}
