package io.github.michaelsibony.docassistant.document;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/documents")
@Tag(name = "Documents", description = "Dépôt et consultation des documents indexés")
public class DocumentController {

    public record DocumentResponse(
            UUID id,
            String title,
            DocumentType type,
            String fileName,
            String mediaType,
            long sizeBytes,
            int pageCount,
            int passageCount,
            Instant createdAt) {

        static DocumentResponse of(Document d) {
            return new DocumentResponse(d.id(), d.title(), d.type(), d.fileName(), d.mediaType(), d.sizeBytes(),
                    d.pageCount(), d.passageCount(), d.createdAt());
        }
    }

    public record PassageResponse(UUID documentId, String documentTitle, int position, Integer page, String content) {
    }

    private final DocumentService service;

    public DocumentController(DocumentService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Déposer un document",
            description = "PDF ou texte (.txt, .md), 10 Mo au plus. Type et titre sont déduits s'ils sont absents.")
    public ResponseEntity<DocumentResponse> upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "type", required = false) DocumentType type,
            @RequestParam(value = "title", required = false) String title) throws IOException {
        Document document = service.ingest(
                new DocumentService.UploadedFile(file.getOriginalFilename(), file.getContentType(), file.getBytes()),
                type, title);
        return ResponseEntity.created(URI.create("/api/documents/" + document.id()))
                .body(DocumentResponse.of(document));
    }

    @GetMapping
    @Operation(summary = "Lister les documents, du plus récent au plus ancien")
    public List<DocumentResponse> list() {
        return service.list().stream().map(DocumentResponse::of).toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un document")
    public DocumentResponse get(@PathVariable UUID id) {
        return DocumentResponse.of(service.get(id));
    }

    @GetMapping("/{id}/passages/{position}")
    @Operation(summary = "Lire un passage, par exemple la source d'une réponse")
    public PassageResponse passage(@PathVariable UUID id, @PathVariable int position) {
        Document document = service.get(id);
        Passage passage = service.passage(id, position);
        return new PassageResponse(id, document.title(), passage.position(), passage.page(), passage.content());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un document et ses passages")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
