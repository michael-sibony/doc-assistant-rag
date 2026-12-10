package io.github.michaelsibony.docassistant.config;

import io.github.michaelsibony.docassistant.ingestion.TextChunker;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CoreConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    TextChunker textChunker(AppProperties properties) {
        return new TextChunker(properties.ingestion().chunkMaxChars(), properties.ingestion().chunkOverlapChars());
    }
}
