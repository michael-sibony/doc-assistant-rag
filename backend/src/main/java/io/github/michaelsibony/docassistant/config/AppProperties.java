package io.github.michaelsibony.docassistant.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration de l'application, validée au démarrage : une valeur incohérente
 * arrête le service au lieu de produire des réponses fausses plus tard.
 */
@Validated
@ConfigurationProperties("app")
public record AppProperties(
        @NotNull Store store,
        List<String> corsAllowedOrigins,
        @NotNull @Valid Seed seed,
        @NotNull @Valid Ingestion ingestion,
        @NotNull @Valid Rag rag,
        @NotNull @Valid Llm llm) {

    /** Où sont rangés les documents et leurs vecteurs. */
    public enum Store {
        /** PostgreSQL + pgvector, le mode normal. */
        POSTGRES,
        /** En mémoire, pour le développement sans base de données. */
        MEMORY
    }

    public record Seed(boolean enabled) {
    }

    public record Ingestion(
            @Min(200) @Max(4000) int chunkMaxChars,
            @Min(0) @Max(1000) int chunkOverlapChars) {
    }

    public record Rag(
            @Min(1) @Max(10) int topK,
            @DecimalMin("0.0") @DecimalMax("1.0") double minScore) {
    }

    public record Llm(
            @NotNull Provider provider,
            @NotNull URI baseUrl,
            String apiKey,
            @NotBlank String chatModel,
            @NotBlank String embeddingModel,
            @Min(8) @Max(4096) int embeddingDimensions,
            Double temperature,
            @NotNull Duration timeout) {

        public enum Provider {
            /** Embeddings par hachage et réponse extractive : déterministe, sans clé ni réseau. */
            LOCAL,
            /** Toute API compatible OpenAI (OpenAI, Mistral, Gemini, Ollama, vLLM...). */
            OPENAI
        }
    }
}
