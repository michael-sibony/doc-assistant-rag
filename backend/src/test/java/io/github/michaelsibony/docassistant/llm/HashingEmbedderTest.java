package io.github.michaelsibony.docassistant.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HashingEmbedderTest {

    private final HashingEmbedder embedder = new HashingEmbedder(384);

    @Test
    @DisplayName("Produit un vecteur normé de la dimension demandée")
    void normalizedVector() {
        float[] vector = embedder.embed("Le contrat de maintenance est renouvelé par tacite reconduction.");

        assertThat(vector).hasSize(384);
        assertThat(Vectors.cosine(vector, vector)).isCloseTo(1.0, within(1e-6));
    }

    @Test
    @DisplayName("Est déterministe : même texte, même vecteur")
    void deterministic() {
        assertThat(embedder.embed("Total TTC : 5 160,00 €")).isEqualTo(embedder.embed("Total TTC : 5 160,00 €"));
    }

    @Test
    @DisplayName("Rapproche la question du passage qui partage son vocabulaire")
    void similarTextsAreCloser() {
        float[] question = embedder.embed("Quel est le préavis de résiliation du contrat ?");
        float[] relevant = embedder.embed("Chaque partie peut résilier le contrat en respectant un préavis de 3 mois.");
        float[] unrelated = embedder.embed("Fourniture de panneaux de contreplaqué bouleau de 18 mm.");

        assertThat(Vectors.cosine(question, relevant)).isGreaterThan(0.3);
        assertThat(Vectors.cosine(question, relevant)).isGreaterThan(Vectors.cosine(question, unrelated) + 0.2);
    }

    @Test
    @DisplayName("Un texte sans terme utile donne le vecteur nul")
    void zeroVector() {
        assertThat(Vectors.isZero(embedder.embed("Qui ? Quand ?"))).isTrue();
    }

    @Test
    @DisplayName("Refuse une dimension trop petite")
    void rejectsTinyDimension() {
        assertThatThrownBy(() -> new HashingEmbedder(4)).isInstanceOf(IllegalArgumentException.class);
    }

    /**
     * Le même fichier est relu par les tests du frontend (hashing-embedder.spec.ts) : si l'une des deux
     * implémentations change, l'une des deux suites échoue et la démonstration ne diverge pas en silence.
     */
    @Test
    @DisplayName("Reproduit exactement le jeu partagé avec l'implémentation TypeScript")
    void matchesSharedFixture() throws IOException {
        JsonNode fixture;
        try (InputStream in = getClass().getResourceAsStream("/fixtures/hashing-embedder.json")) {
            fixture = new ObjectMapper().readTree(in);
        }
        HashingEmbedder fixtureEmbedder = new HashingEmbedder(fixture.get("dimensions").asInt());
        for (JsonNode testCase : fixture.get("cases")) {
            String text = testCase.get("text").asText();
            List<String> expectedTerms = new ArrayList<>();
            testCase.get("terms").forEach(t -> expectedTerms.add(t.asText()));
            float[] vector = fixtureEmbedder.embed(text);

            assertThat(TextNormalizer.terms(text)).as(text).isEqualTo(expectedTerms);
            for (int i = 0; i < vector.length; i++) {
                JsonNode expected = testCase.get("vector").get(String.valueOf(i));
                double expectedValue = expected == null ? 0.0 : expected.asDouble();
                assertThat((double) vector[i]).as("%s, composante %d", text, i).isCloseTo(expectedValue, within(1e-6));
            }
        }
    }
}
