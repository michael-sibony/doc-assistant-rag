package io.github.michaelsibony.docassistant.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.michaelsibony.docassistant.config.AppProperties;
import io.github.michaelsibony.docassistant.document.DocumentType;
import io.github.michaelsibony.docassistant.document.Passage;
import io.github.michaelsibony.docassistant.llm.AnswerGenerator;
import io.github.michaelsibony.docassistant.llm.Generation;
import io.github.michaelsibony.docassistant.llm.HashingEmbedder;
import io.github.michaelsibony.docassistant.store.DocumentStore;
import io.github.michaelsibony.docassistant.store.ScoredPassage;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RagServiceTest {

    @Mock
    private DocumentStore store;

    @Mock
    private AnswerGenerator generator;

    private RagService service;

    @BeforeEach
    void setUp() {
        AppProperties properties = new AppProperties(AppProperties.Store.MEMORY, List.of(),
                new AppProperties.Seed(false), new AppProperties.Ingestion(800, 150), new AppProperties.Rag(4, 0.2),
                new AppProperties.Llm(AppProperties.Llm.Provider.LOCAL, URI.create("http://localhost"), "", "c", "e",
                        64, null, Duration.ofSeconds(1)));
        service = new RagService(store, new HashingEmbedder(64), generator, properties);
    }

    private static ScoredPassage passage(String title, double score) {
        return new ScoredPassage(new Passage(UUID.randomUUID(), UUID.randomUUID(), 0, 1, "Contenu de " + title), title,
                DocumentType.CONTRACT, score);
    }

    @Test
    @DisplayName("Sans passage au-dessus du seuil, refuse sans appeler le générateur")
    void belowThreshold() {
        given(store.search(any(), eq(4 * RagService.CANDIDATE_FACTOR), eq(null)))
                .willReturn(List.of(passage("Contrat", 0.15)));

        Answer answer = service.ask(new Question("Quel est le préavis ?", null, null));

        assertThat(answer).isInstanceOf(Answer.NotFound.class);
        verify(generator, never()).generate(anyString(), anyList());
    }

    @Test
    @DisplayName("Ne transmet au générateur que les passages au-dessus du seuil, et marque ceux qui sont cités")
    void answered() {
        given(store.search(any(), anyInt(), any())).willReturn(List.of(
                passage("Contrat", 0.8), passage("Avenant", 0.5), passage("Facture", 0.1)));
        given(generator.generate(anyString(), anyList())).willReturn(new Generation.Text("Préavis de 3 mois [2]."));
        given(generator.name()).willReturn("test");

        Answer answer = service.ask(new Question("Quel est le préavis ?", null, null));

        assertThat(answer).isInstanceOfSatisfying(Answer.Answered.class, a -> {
            assertThat(a.text()).isEqualTo("Préavis de 3 mois [2].");
            assertThat(a.sources()).extracting(Source::documentTitle).containsExactly("Contrat", "Avenant");
            assertThat(a.sources()).extracting(Source::cited).containsExactly(false, true);
            assertThat(a.sources()).extracting(Source::number).containsExactly(1, 2);
        });
    }

    @Test
    @DisplayName("Le refus du générateur devient une absence de réponse, sources consultées jointes")
    void generatorRefuses() {
        given(store.search(any(), anyInt(), any())).willReturn(List.of(passage("Contrat", 0.8)));
        given(generator.generate(anyString(), anyList())).willReturn(new Generation.NoAnswer());

        Answer answer = service.ask(new Question("Quel est le chiffre d'affaires ?", null, null));

        assertThat(answer).isInstanceOfSatisfying(Answer.NotFound.class,
                a -> assertThat(a.sources()).singleElement().extracting(Source::cited).isEqualTo(false));
    }

    @Test
    @DisplayName("Transmet le filtre de type et borne le nombre de passages demandé")
    void typeFilterAndTopK() {
        int candidates = RagService.MAX_TOP_K * RagService.CANDIDATE_FACTOR;
        given(store.search(any(), eq(candidates), eq(DocumentType.INVOICE))).willReturn(List.of());

        service.ask(new Question("Montant de la facture ?", DocumentType.INVOICE, 50));

        verify(store).search(any(), eq(candidates), eq(DocumentType.INVOICE));
    }

    @Test
    @DisplayName("Reclasse les candidats : le document dont le titre porte la référence demandée passe devant")
    void titleBoostReranks() {
        given(store.search(any(), anyInt(), any())).willReturn(List.of(
                passage("Facture F-2026-0157", 0.35), passage("Facture F-2026-0142", 0.32),
                passage("Contrat", 0.30), passage("Avenant", 0.29), passage("Note", 0.28)));
        given(generator.generate(anyString(), anyList())).willReturn(new Generation.Text("Client Alpha [1]."));

        Answer answer = service.ask(new Question("Qui est le client de la facture F-2026-0142 ?", null, null));

        assertThat(answer.sources()).extracting(Source::documentTitle)
                .containsExactly("Facture F-2026-0142", "Facture F-2026-0157", "Contrat", "Avenant");
        assertThat(answer.sources().getFirst().score()).isEqualTo(0.32);
    }

    @Test
    @DisplayName("Une question sans terme exploitable ne déclenche aucune recherche")
    void emptyQuestion() {
        Answer answer = service.ask(new Question("Qui ? Quand ?", null, null));

        assertThat(answer).isInstanceOf(Answer.NotFound.class);
        verify(store, never()).search(any(), anyInt(), any());
    }
}
