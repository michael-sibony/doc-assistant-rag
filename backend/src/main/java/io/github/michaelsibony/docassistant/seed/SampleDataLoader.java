package io.github.michaelsibony.docassistant.seed;

import io.github.michaelsibony.docassistant.document.DocumentService;
import io.github.michaelsibony.docassistant.store.DocumentStore;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

/**
 * Au premier démarrage, indexe les documents d'exemple d'une PME fictive
 * ({@code src/main/resources/samples}) pour que l'application soit utilisable tout de suite.
 */
@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
public class SampleDataLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SampleDataLoader.class);
    static final String LOCATION = "classpath:samples/*.txt";

    private final DocumentService documents;
    private final DocumentStore store;

    public SampleDataLoader(DocumentService documents, DocumentStore store) {
        this.documents = documents;
        this.store = store;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (store.count() > 0) {
            log.info("Documents déjà présents : jeu d'exemple non rechargé");
            return;
        }
        Resource[] samples = new PathMatchingResourcePatternResolver().getResources(LOCATION);
        Arrays.sort(samples, Comparator.comparing(Resource::getFilename));
        for (Resource sample : samples) {
            documents.ingest(new DocumentService.UploadedFile(sample.getFilename(), "text/plain",
                    sample.getContentAsByteArray()), null, null);
        }
        log.info("{} documents d'exemple indexés (PME fictive)", samples.length);
    }
}
