package io.github.michaelsibony.docassistant.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@EnableConfigurationProperties(AppProperties.class)
public class WebConfig implements WebMvcConfigurer {

    private final AppProperties properties;

    public WebConfig(AppProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        List<String> origins = properties.corsAllowedOrigins() == null ? List.of() : properties.corsAllowedOrigins();
        if (!origins.isEmpty()) {
            registry.addMapping("/api/**")
                    .allowedOrigins(origins.toArray(String[]::new))
                    .allowedMethods("GET", "POST", "DELETE");
        }
    }

    @Bean
    OpenAPI documentation() {
        return new OpenAPI().info(new Info()
                .title("doc-assistant-rag")
                .version("1.0.0")
                .description("""
                        Questions en langage naturel sur des factures et des contrats. \
                        Les documents sont découpés en passages, vectorisés et indexés dans PostgreSQL (pgvector). \
                        Chaque réponse cite les passages dont elle est tirée.""")
                .license(new License().name("MIT")));
    }
}
