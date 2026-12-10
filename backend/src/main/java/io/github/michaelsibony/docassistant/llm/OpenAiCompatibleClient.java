package io.github.michaelsibony.docassistant.llm;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.michaelsibony.docassistant.config.AppProperties;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Client des routes {@code /embeddings} et {@code /chat/completions} au format OpenAI, que
 * reprennent la plupart des fournisseurs (OpenAI, Mistral, Gemini en mode compatible, Ollama,
 * vLLM). L'adresse, la clé et les modèles viennent de la configuration.
 */
public class OpenAiCompatibleClient {

    record EmbeddingRequest(String model, List<String> input, Integer dimensions) {
    }

    record EmbeddingResponse(List<EmbeddingData> data) {
        record EmbeddingData(int index, float[] embedding) {
        }
    }

    record Message(String role, String content) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ChatRequest(String model, List<Message> messages, Double temperature) {
    }

    record ChatResponse(List<Choice> choices) {
        record Choice(Message message) {
        }
    }

    private final RestClient http;
    private final AppProperties.Llm config;

    public OpenAiCompatibleClient(RestClient.Builder builder, AppProperties.Llm config) {
        this.config = config;
        this.http = builder
                .baseUrl(config.baseUrl().toString())
                .defaultHeaders(headers -> {
                    if (StringUtils.hasText(config.apiKey())) {
                        headers.setBearerAuth(config.apiKey());
                    }
                })
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
                    throw new LlmUnavailableException(
                            "Le fournisseur de modèle a répondu HTTP " + response.getStatusCode().value());
                })
                .build();
    }

    /** Vecteurs des textes, dans l'ordre des textes (l'API peut les renvoyer dans un autre ordre). */
    public List<float[]> embed(List<String> inputs) {
        EmbeddingResponse response = call(() -> http.post()
                .uri("/embeddings")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new EmbeddingRequest(config.embeddingModel(), inputs, config.embeddingDimensions()))
                .retrieve()
                .body(EmbeddingResponse.class));
        if (response == null || response.data() == null || response.data().size() != inputs.size()) {
            throw new LlmUnavailableException("Réponse d'embeddings incomplète");
        }
        return response.data().stream()
                .sorted(Comparator.comparingInt(EmbeddingResponse.EmbeddingData::index))
                .map(EmbeddingResponse.EmbeddingData::embedding)
                .toList();
    }

    public String complete(String systemPrompt, String userPrompt) {
        ChatResponse response = call(() -> http.post()
                .uri("/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ChatRequest(config.chatModel(),
                        List.of(new Message("system", systemPrompt), new Message("user", userPrompt)),
                        config.temperature()))
                .retrieve()
                .body(ChatResponse.class));
        if (response == null || response.choices() == null || response.choices().isEmpty()
                || response.choices().getFirst().message() == null
                || !StringUtils.hasText(response.choices().getFirst().message().content())) {
            throw new LlmUnavailableException("Le fournisseur de modèle a renvoyé une réponse vide");
        }
        return response.choices().getFirst().message().content();
    }

    private static <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (ResourceAccessException e) {
            throw new LlmUnavailableException("Fournisseur de modèle injoignable", e);
        }
    }
}
