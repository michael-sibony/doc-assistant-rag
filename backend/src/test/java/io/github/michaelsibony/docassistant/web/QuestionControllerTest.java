package io.github.michaelsibony.docassistant.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.michaelsibony.docassistant.document.DocumentType;
import io.github.michaelsibony.docassistant.llm.LlmUnavailableException;
import io.github.michaelsibony.docassistant.rag.Answer;
import io.github.michaelsibony.docassistant.rag.QuestionController;
import io.github.michaelsibony.docassistant.rag.RagService;
import io.github.michaelsibony.docassistant.rag.Source;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(QuestionController.class)
class QuestionControllerTest {

    private static final Source SOURCE = new Source(1, UUID.randomUUID(), "Contrat de maintenance",
            DocumentType.CONTRACT, 2, null, "Préavis de 3 mois.", 0.61, true);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RagService ragService;

    private static MockHttpServletRequestBuilder ask(String json) {
        return post("/api/questions").contentType(MediaType.APPLICATION_JSON).content(json);
    }

    @Test
    @DisplayName("Réponse trouvée : texte, sources numérotées et nom du générateur")
    void answered() throws Exception {
        given(ragService.ask(argThat(q -> q.text().equals("Quel préavis ?") && q.documentType() == DocumentType.CONTRACT)))
                .willReturn(new Answer.Answered("Préavis de 3 mois. [1]", List.of(SOURCE), "extractif-local"));

        mvc.perform(ask("{\"question\": \"  Quel préavis ?  \", \"documentType\": \"CONTRACT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANSWERED"))
                .andExpect(jsonPath("$.answer").value("Préavis de 3 mois. [1]"))
                .andExpect(jsonPath("$.sources[0].number").value(1))
                .andExpect(jsonPath("$.sources[0].cited").value(true))
                .andExpect(jsonPath("$.sources[0].page").doesNotExist())
                .andExpect(jsonPath("$.generator").value("extractif-local"))
                .andExpect(jsonPath("$.durationMs").isNumber());
    }

    @Test
    @DisplayName("Pas de réponse dans les documents : statut NOT_FOUND et motif, jamais une réponse inventée")
    void notFound() throws Exception {
        given(ragService.ask(any())).willReturn(
                new Answer.NotFound("Aucun passage des documents ne correspond à la question.", List.of(), "x"));

        mvc.perform(ask("{\"question\": \"Recette de la tarte aux pommes ?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NOT_FOUND"))
                .andExpect(jsonPath("$.sources").isEmpty());
    }

    @Test
    @DisplayName("Question vide ou trop longue : 400 avec le champ en cause")
    void validation() throws Exception {
        mvc.perform(ask("{\"question\": \"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation"))
                .andExpect(jsonPath("$.errors.question").exists());
        mvc.perform(ask("{\"question\": \"" + "a".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(ask("{\"question\": \"Quel préavis ?\", \"topK\": 0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.topK").exists());
    }

    @Test
    @DisplayName("Type de document inconnu ou JSON illisible : 400")
    void unreadableBody() throws Exception {
        mvc.perform(ask("{\"question\": \"Quel préavis ?\", \"documentType\": \"DEVIS\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(ask("{pas du json")).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Fournisseur de modèle injoignable : 503 explicite, sans détail technique")
    void llmUnavailable() throws Exception {
        given(ragService.ask(any())).willThrow(new LlmUnavailableException("Connection refused: llm.interne.test"));

        mvc.perform(ask("{\"question\": \"Quel préavis ?\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("fournisseur_indisponible"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("llm.interne.test"))));
    }
}
