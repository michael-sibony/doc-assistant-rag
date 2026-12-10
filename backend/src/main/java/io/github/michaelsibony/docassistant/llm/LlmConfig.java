package io.github.michaelsibony.docassistant.llm;

import io.github.michaelsibony.docassistant.config.AppProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Choix du fournisseur par la propriété {@code app.llm.provider} (variable {@code LLM_PROVIDER}) :
 * {@code local} par défaut, sans clé, ou {@code openai} pour toute API compatible.
 */
@Configuration
class LlmConfig {

    private static final Logger log = LoggerFactory.getLogger(LlmConfig.class);

    @Bean
    @ConditionalOnProperty(name = "app.llm.provider", havingValue = "openai")
    OpenAiCompatibleClient openAiCompatibleClient(RestClient.Builder builder, AppProperties properties) {
        AppProperties.Llm llm = properties.llm();
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(llm.timeout());
        log.info("Fournisseur de modèle compatible OpenAI : {} (réponses : {}, embeddings : {})",
                llm.baseUrl(), llm.chatModel(), llm.embeddingModel());
        return new OpenAiCompatibleClient(builder.requestFactory(requestFactory), llm);
    }

    @Bean
    Embedder embedder(AppProperties properties, ObjectProvider<OpenAiCompatibleClient> client) {
        AppProperties.Llm llm = properties.llm();
        return switch (llm.provider()) {
            case LOCAL -> new HashingEmbedder(llm.embeddingDimensions());
            case OPENAI -> new OpenAiEmbedder(client.getObject(), llm.embeddingDimensions(), llm.embeddingModel());
        };
    }

    @Bean
    AnswerGenerator answerGenerator(AppProperties properties, ObjectProvider<OpenAiCompatibleClient> client) {
        return switch (properties.llm().provider()) {
            case LOCAL -> {
                log.info("Mode local : embeddings par hachage et réponses extractives, aucun appel externe");
                yield new ExtractiveAnswerGenerator();
            }
            case OPENAI -> new OpenAiAnswerGenerator(client.getObject(), new PromptBuilder(), properties.llm().chatModel());
        };
    }
}
