package io.github.michaelsibony.docassistant;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Les parcours complets sur le stockage en mémoire : tournent partout, sans Docker. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("memory")
class MemoryProfileEndToEndTest extends EndToEndScenarios {
}
