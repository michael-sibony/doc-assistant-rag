package io.github.michaelsibony.docassistant.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.michaelsibony.docassistant.config.AppProperties;
import io.github.michaelsibony.docassistant.document.DocumentType;
import io.github.michaelsibony.docassistant.document.Passage;
import io.github.michaelsibony.docassistant.store.ScoredPassage;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Le contrat HTTP avec le fournisseur, vérifié contre un serveur simulé : aucune clé, aucun réseau. */
class OpenAiCompatibleClientTest {

    private static final AppProperties.Llm CONFIG = new AppProperties.Llm(
            AppProperties.Llm.Provider.OPENAI, URI.create("https://llm.example.test/v1"), "cle-de-test",
            "modele-reponse", "modele-embeddings", 3, 0.0, Duration.ofSeconds(5));

    private MockRestServiceServer server;
    private OpenAiCompatibleClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new OpenAiCompatibleClient(builder, CONFIG);
    }

    @Test
    @DisplayName("Embeddings : envoie modèle, textes et dimension, remet les vecteurs dans l'ordre des textes")
    void embeddings() {
        server.expect(requestTo("https://llm.example.test/v1/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer cle-de-test"))
                .andExpect(jsonPath("$.model").value("modele-embeddings"))
                .andExpect(jsonPath("$.input[1]").value("deuxième"))
                .andExpect(jsonPath("$.dimensions").value(3))
                .andRespond(withSuccess("""
                        {"data": [
                          {"index": 1, "embedding": [0.0, 1.0, 0.0]},
                          {"index": 0, "embedding": [1.0, 0.0, 0.0]}
                        ]}""", MediaType.APPLICATION_JSON));

        List<float[]> vectors = client.embed(List.of("premier", "deuxième"));

        assertThat(vectors.get(0)).containsExactly(1f, 0f, 0f);
        assertThat(vectors.get(1)).containsExactly(0f, 1f, 0f);
        server.verify();
    }

    @Test
    @DisplayName("Réponse : envoie consignes et question en deux messages et renvoie le texte du modèle")
    void chatCompletion() {
        server.expect(requestTo("https://llm.example.test/v1/chat/completions"))
                .andExpect(jsonPath("$.model").value("modele-reponse"))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[1].content").value("Extraits et question"))
                .andExpect(jsonPath("$.temperature").value(0.0))
                .andRespond(withSuccess("""
                        {"choices": [{"message": {"role": "assistant", "content": "Préavis de 3 mois [1]."}}]}""",
                        MediaType.APPLICATION_JSON));

        assertThat(client.complete("Consignes", "Extraits et question")).isEqualTo("Préavis de 3 mois [1].");
    }

    @Test
    @DisplayName("Sans température configurée, le champ n'est pas envoyé (certains modèles le refusent)")
    void omitsTemperature() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer localServer = MockRestServiceServer.bindTo(builder).build();
        AppProperties.Llm noTemperature = new AppProperties.Llm(CONFIG.provider(), CONFIG.baseUrl(), "",
                CONFIG.chatModel(), CONFIG.embeddingModel(), 3, null, CONFIG.timeout());
        localServer.expect(requestTo("https://llm.example.test/v1/chat/completions"))
                .andExpect(content().string(Matchers.not(Matchers.containsString("temperature"))))
                .andExpect(request -> assertThat(request.getHeaders().containsKey("Authorization")).isFalse())
                .andRespond(withSuccess("{\"choices\": [{\"message\": {\"content\": \"ok\"}}]}",
                        MediaType.APPLICATION_JSON));

        assertThat(new OpenAiCompatibleClient(builder, noTemperature).complete("s", "u")).isEqualTo("ok");
    }

    @Test
    @DisplayName("Une erreur du fournisseur (quota, panne) devient LlmUnavailableException")
    void providerError() {
        server.expect(requestTo("https://llm.example.test/v1/chat/completions"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> client.complete("s", "u"))
                .isInstanceOf(LlmUnavailableException.class)
                .hasMessageContaining("429");
    }

    @Test
    @DisplayName("Le générateur traduit le refus du modèle en absence de réponse")
    void generatorDetectsRefusal() {
        server.expect(requestTo("https://llm.example.test/v1/chat/completions"))
                .andRespond(withSuccess("{\"choices\": [{\"message\": {\"content\": \"INFORMATION_ABSENTE\"}}]}",
                        MediaType.APPLICATION_JSON));
        OpenAiAnswerGenerator generator = new OpenAiAnswerGenerator(client, new PromptBuilder(), "modele-reponse");
        ScoredPassage passage = new ScoredPassage(new Passage(UUID.randomUUID(), UUID.randomUUID(), 0, null, "Texte"),
                "Titre", DocumentType.OTHER, 0.5);

        assertThat(generator.generate("Question ?", List.of(passage))).isInstanceOf(Generation.NoAnswer.class);
    }

    @Test
    @DisplayName("L'embedder découpe en lots, vérifie la dimension et renvoie des vecteurs normés")
    void embedderBatches() {
        int total = OpenAiEmbedder.BATCH_SIZE + 1;
        server.expect(times(2), requestTo("https://llm.example.test/v1/embeddings"))
                .andRespond(request -> {
                    String body = ((MockClientHttpRequest) request).getBodyAsString();
                    int count = body.split("\"texte-", -1).length - 1;
                    String data = String.join(",", IntStream.range(0, count)
                            .mapToObj(i -> "{\"index\": " + i + ", \"embedding\": [3.0, 4.0, 0.0]}").toList());
                    return withSuccess("{\"data\": [" + data + "]}", MediaType.APPLICATION_JSON).createResponse(request);
                });
        OpenAiEmbedder embedder = new OpenAiEmbedder(client, 3, "modele-embeddings");

        List<float[]> vectors = embedder.embedAll(IntStream.range(0, total).mapToObj(i -> "texte-" + i).toList());

        assertThat(vectors).hasSize(total).allSatisfy(v -> assertThat(v).containsExactly(0.6f, 0.8f, 0f));
        server.verify();
    }
}
