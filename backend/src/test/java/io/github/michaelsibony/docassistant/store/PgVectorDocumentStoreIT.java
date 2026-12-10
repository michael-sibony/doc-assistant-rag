package io.github.michaelsibony.docassistant.store;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Le même contrat contre un vrai PostgreSQL 17 avec l'extension pgvector, schéma créé par
 * les migrations Flyway. Ignoré si Docker est absent ; toujours exécuté en intégration continue.
 *
 * <p>Pas de transaction de test annulée à la fin : le stockage valide ses propres transactions,
 * comme en exploitation (la contrainte d'unicité, notamment, doit être vraiment évaluée).
 * Les tables sont vidées avant chaque test.
 */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import(PgVectorDocumentStore.class)
@Testcontainers(disabledWithoutDocker = true)
class PgVectorDocumentStoreIT extends DocumentStoreContract {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres"));

    @Autowired
    private PgVectorDocumentStore store;

    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void emptyTables() {
        jdbc.sql("DELETE FROM document").update();
    }

    @Override
    protected DocumentStore store() {
        return store;
    }
}
