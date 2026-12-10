package io.github.michaelsibony.docassistant;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.michaelsibony.docassistant.testing.PdfFixtures;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Parcours complets par HTTP, application démarrée avec le jeu d'exemple. Joués deux fois :
 * en mémoire ({@code MemoryProfileEndToEndTest}) et sur PostgreSQL + pgvector ({@code PostgresEndToEndIT}).
 *
 * <p>Les questions de référence viennent de {@code fixtures/questions.json}, le même fichier que
 * relit la démonstration TypeScript : backend et démonstration doivent répondre pareil.
 */
abstract class EndToEndScenarios {

    record GoldenQuestion(String question, String status, String document, String contains) {
        @Override
        public String toString() {
            return question;
        }
    }

    @LocalServerPort
    private int port;

    private RestClient http;

    @BeforeEach
    void setUpClient() {
        http = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
                })
                .build();
    }

    static Stream<GoldenQuestion> goldenQuestions() throws IOException {
        try (InputStream in = EndToEndScenarios.class.getResourceAsStream("/fixtures/questions.json")) {
            JsonNode root = new ObjectMapper().readTree(in);
            return StreamSupport.stream(root.spliterator(), false)
                    .map(n -> new GoldenQuestion(n.get("question").asText(), n.get("status").asText(),
                            n.path("document").asText(null), n.path("contains").asText(null)))
                    .toList()
                    .stream();
        }
    }

    private JsonNode ask(String question) {
        return http.post().uri("/api/questions").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("question", question))
                .retrieve().body(JsonNode.class);
    }

    @Test
    @DisplayName("Au démarrage, les six documents de la PME fictive sont indexés")
    void seedsSampleDocuments() {
        JsonNode documents = http.get().uri("/api/documents").retrieve().body(JsonNode.class);

        assertThat(documents).hasSize(6);
        assertThat(documents.findValuesAsText("type")).containsOnly("INVOICE", "CONTRACT");
        assertThat(documents.findValuesAsText("title"))
                .contains("Facture F-2026-0142 de Menuiserie Exemple à Cabinet Alpha Conseil");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("goldenQuestions")
    @DisplayName("Questions de référence : bonne réponse, tirée du bon document")
    void answersGoldenQuestions(GoldenQuestion golden) {
        JsonNode answer = ask(golden.question());

        assertThat(answer.get("status").asText()).isEqualTo(golden.status());
        if (golden.status().equals("ANSWERED")) {
            assertThat(answer.get("answer").asText()).contains(golden.contains()).containsPattern("\\[\\d]");
            JsonNode firstCited = StreamSupport.stream(answer.get("sources").spliterator(), false)
                    .filter(s -> s.get("cited").asBoolean())
                    .findFirst()
                    .orElseThrow();
            assertThat(firstCited.get("documentTitle").asText()).isEqualTo(golden.document());
        }
    }

    @Test
    @DisplayName("Un PDF déposé devient interrogeable, ses sources sont consultables, puis il se supprime")
    void uploadAskAndDelete() throws IOException {
        byte[] pdf = PdfFixtures.pdf("Bon de commande BC-77 pour des escaliers en frêne.",
                "Le délai de livraison des escaliers est de 6 semaines après acompte.");
        ResponseEntity<JsonNode> created = upload("bon-de-commande-bc-77.pdf", pdf);
        assertThat(created.getStatusCode().value()).isEqualTo(201);
        String id = created.getBody().get("id").asText();
        assertThat(created.getHeaders().getLocation()).hasToString("/api/documents/" + id);
        assertThat(created.getBody().get("pageCount").asInt()).isEqualTo(2);

        JsonNode answer = ask("Quel est le délai de livraison des escaliers ?");
        assertThat(answer.get("status").asText()).isEqualTo("ANSWERED");
        assertThat(answer.get("answer").asText()).contains("6 semaines");
        JsonNode source = answer.get("sources").get(0);
        assertThat(source.get("documentId").asText()).isEqualTo(id);
        assertThat(source.get("page").asInt()).isEqualTo(2);

        JsonNode passage = http.get().uri("/api/documents/{id}/passages/{position}", id, source.get("position").asInt())
                .retrieve().body(JsonNode.class);
        assertThat(passage.get("content").asText()).contains("6 semaines");

        assertThat(upload("copie.pdf", pdf).getStatusCode().value()).isEqualTo(409);
        assertThat(http.delete().uri("/api/documents/{id}", id).retrieve().toBodilessEntity().getStatusCode().value())
                .isEqualTo(204);
        assertThat(http.get().uri("/api/documents/{id}", id).retrieve().toBodilessEntity().getStatusCode().value())
                .isEqualTo(404);
        assertThat(ask("Quel est le délai de livraison des escaliers ?").get("sources").findValuesAsText("documentId"))
                .doesNotContain(id);
    }

    @Test
    @DisplayName("Documentation OpenAPI et sonde de santé exposées")
    void openApiAndHealth() {
        String openApi = http.get().uri("/v3/api-docs").retrieve().body(String.class);
        assertThat(openApi).contains("/api/questions", "/api/documents/{id}/passages/{position}");

        JsonNode health = http.get().uri("/actuator/health").retrieve().body(JsonNode.class);
        assertThat(health.get("status").asText()).isEqualTo("UP");
    }

    private ResponseEntity<JsonNode> upload(String fileName, byte[] content) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return fileName;
            }
        });
        return http.post().uri("/api/documents").contentType(MediaType.MULTIPART_FORM_DATA).body(form)
                .retrieve().toEntity(JsonNode.class);
    }
}
