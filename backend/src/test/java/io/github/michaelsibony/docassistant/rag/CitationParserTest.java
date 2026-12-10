package io.github.michaelsibony.docassistant.rag;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CitationParserTest {

    @Test
    @DisplayName("Relève les renvois simples et groupés, sans doublon, dans l'ordre d'apparition")
    void parsesCitations() {
        CitationParser.ParsedAnswer parsed = CitationParser.parse(
                "Le préavis est de 3 mois [2]. Le prix passe à 5 400 € [1, 3][2].", 3);

        assertThat(parsed.cited()).containsExactly(2, 1, 3);
        assertThat(parsed.text()).isEqualTo("Le préavis est de 3 mois [2]. Le prix passe à 5 400 € [1, 3][2].");
    }

    @Test
    @DisplayName("Retire du texte les renvois vers des passages qui n'ont pas été consultés")
    void dropsInventedCitations() {
        CitationParser.ParsedAnswer parsed = CitationParser.parse("Montant de 5 160 € [7]. Échéance le 2 avril [1, 9].", 2);

        assertThat(parsed.cited()).containsExactly(1);
        assertThat(parsed.text()).isEqualTo("Montant de 5 160 €. Échéance le 2 avril [1].");
    }

    @Test
    @DisplayName("Une réponse sans renvoi est rendue telle quelle")
    void noCitation() {
        CitationParser.ParsedAnswer parsed = CitationParser.parse("Le contrat dure 12 mois.", 4);

        assertThat(parsed.cited()).isEmpty();
        assertThat(parsed.text()).isEqualTo("Le contrat dure 12 mois.");
    }

    @Test
    @DisplayName("Ignore les crochets qui ne contiennent pas de numéro")
    void ignoresOtherBrackets() {
        CitationParser.ParsedAnswer parsed = CitationParser.parse("Voir l'annexe [A] et [1].", 1);

        assertThat(parsed.cited()).containsExactly(1);
        assertThat(parsed.text()).isEqualTo("Voir l'annexe [A] et [1].");
    }
}
