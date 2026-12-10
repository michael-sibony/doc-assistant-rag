package io.github.michaelsibony.docassistant.llm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TextNormalizerTest {

    @Test
    @DisplayName("Retire accents et majuscules, ligatures comprises")
    void foldsAccentsAndCase() {
        assertThat(TextNormalizer.fold("Échéance des ŒUVRES à Noël")).isEqualTo("echeance des oeuvres a noel");
    }

    @Test
    @DisplayName("Écarte les mots vides et les lettres isolées")
    void dropsStopWords() {
        assertThat(TextNormalizer.terms("Quel est le délai de l'intervention ?")).containsExactly("delai", "interv");
    }

    @Test
    @DisplayName("Ramène singulier et pluriel à la même racine")
    void stemsPlurals() {
        assertThat(TextNormalizer.terms("facture factures pénalité pénalités délai délais"))
                .containsExactly("factur", "factur", "penali", "penali", "delai", "delai");
    }

    @Test
    @DisplayName("Garde les nombres intacts, même longs")
    void keepsNumbers() {
        assertThat(TextNormalizer.terms("Facture F-2026-0142 du 12345678")).containsExactly("factur", "2026", "0142",
                "12345678");
    }

    @Test
    @DisplayName("Un texte vide ou sans terme utile ne produit aucun terme")
    void emptyText() {
        assertThat(TextNormalizer.terms("")).isEmpty();
        assertThat(TextNormalizer.terms("Où ? Qui ? Quand ?")).isEmpty();
    }
}
