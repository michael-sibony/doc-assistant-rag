package io.github.michaelsibony.docassistant.ingestion;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SentencesTest {

    @Test
    @DisplayName("Chaque ligne de facture reste un segment distinct")
    void invoiceLines() {
        assertThat(Sentences.split("Total HT : 4 300,00 €\nTVA 20 % : 860,00 €\n\nTotal TTC : 5 160,00 €"))
                .containsExactly("Total HT : 4 300,00 €", "TVA 20 % : 860,00 €", "Total TTC : 5 160,00 €");
    }

    @Test
    @DisplayName("Recolle une phrase coupée par la mise en page, puis sépare les phrases")
    void reflowsWrappedLines() {
        String pdfText = "Chaque partie peut résilier le contrat en\nrespectant un préavis de 3 mois. Le prix est révisé\nchaque année.";

        assertThat(Sentences.split(pdfText)).containsExactly(
                "Chaque partie peut résilier le contrat en respectant un préavis de 3 mois.",
                "Le prix est révisé chaque année.");
    }
}
