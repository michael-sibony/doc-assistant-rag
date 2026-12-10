package io.github.michaelsibony.docassistant.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.michaelsibony.docassistant.document.Document;
import io.github.michaelsibony.docassistant.document.DocumentController;
import io.github.michaelsibony.docassistant.document.DocumentNotFoundException;
import io.github.michaelsibony.docassistant.document.DocumentService;
import io.github.michaelsibony.docassistant.document.DocumentType;
import io.github.michaelsibony.docassistant.document.DuplicateDocumentException;
import io.github.michaelsibony.docassistant.document.Passage;
import io.github.michaelsibony.docassistant.ingestion.UnsupportedDocumentException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(DocumentController.class)
class DocumentControllerTest {

    private static final UUID ID = UUID.fromString("7d0f4b8e-2c1a-4a5e-9f3b-1e2d3c4b5a69");
    private static final Document INVOICE = new Document(ID, "Facture F-2026-0142", DocumentType.INVOICE,
            "facture.pdf", "application/pdf", 20480, 2, 3, "a".repeat(64), Instant.parse("2026-03-03T10:00:00Z"));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private DocumentService service;

    private static MockMultipartFile file(String name) {
        return new MockMultipartFile("file", name, "application/pdf", "%PDF-1.7".getBytes());
    }

    @Test
    @DisplayName("POST /api/documents : 201, en-tête Location et description du document")
    void upload() throws Exception {
        given(service.ingest(any(), eq(DocumentType.INVOICE), eq("Facture"))).willReturn(INVOICE);

        mvc.perform(multipart("/api/documents").file(file("facture.pdf")).param("type", "INVOICE").param("title", "Facture"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/documents/" + ID))
                .andExpect(jsonPath("$.title").value("Facture F-2026-0142"))
                .andExpect(jsonPath("$.type").value("INVOICE"))
                .andExpect(jsonPath("$.passageCount").value(3))
                .andExpect(jsonPath("$.contentHash").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/documents : la liste des documents")
    void list() throws Exception {
        given(service.list()).willReturn(List.of(INVOICE));

        mvc.perform(get("/api/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(ID.toString()))
                .andExpect(jsonPath("$[0].pageCount").value(2));
    }

    @Test
    @DisplayName("GET d'un passage : le texte cité par une réponse")
    void passage() throws Exception {
        given(service.get(ID)).willReturn(INVOICE);
        given(service.passage(ID, 1)).willReturn(new Passage(UUID.randomUUID(), ID, 1, 2, "Total TTC : 5 160,00 €"));

        mvc.perform(get("/api/documents/{id}/passages/{position}", ID, 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentTitle").value("Facture F-2026-0142"))
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.content").value("Total TTC : 5 160,00 €"));
    }

    @Test
    @DisplayName("Document inconnu : 404 au format problem+json avec un code stable")
    void notFound() throws Exception {
        given(service.get(ID)).willThrow(new DocumentNotFoundException(ID));

        mvc.perform(get("/api/documents/{id}", ID))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("document_introuvable"))
                .andExpect(jsonPath("$.title").value("Document introuvable"));
    }

    @Test
    @DisplayName("DELETE : 204, puis 404 si le document n'existe plus")
    void deleteDocument() throws Exception {
        mvc.perform(delete("/api/documents/{id}", ID)).andExpect(status().isNoContent());

        willThrow(new DocumentNotFoundException(ID)).given(service).delete(ID);
        mvc.perform(delete("/api/documents/{id}", ID)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Format refusé : 415 ; fichier déjà déposé : 409")
    void rejectedUploads() throws Exception {
        given(service.ingest(any(), any(), any()))
                .willThrow(new UnsupportedDocumentException("Format non pris en charge"))
                .willThrow(new DuplicateDocumentException("facture.pdf"));

        mvc.perform(multipart("/api/documents").file(file("tableau.xlsx")))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("format_non_pris_en_charge"));
        mvc.perform(multipart("/api/documents").file(file("facture.pdf")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("document_en_double"));
    }

    @Test
    @DisplayName("Requêtes mal formées : fichier absent, identifiant ou type invalide, toutes en 400")
    void badRequests() throws Exception {
        mvc.perform(multipart("/api/documents")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/documents/pas-un-uuid")).andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/documents").file(file("f.pdf")).param("type", "DEVIS"))
                .andExpect(status().isBadRequest());
    }
}
