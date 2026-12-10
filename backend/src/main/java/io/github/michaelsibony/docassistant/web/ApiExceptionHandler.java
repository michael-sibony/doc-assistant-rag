package io.github.michaelsibony.docassistant.web;

import io.github.michaelsibony.docassistant.document.DocumentNotFoundException;
import io.github.michaelsibony.docassistant.document.DuplicateDocumentException;
import io.github.michaelsibony.docassistant.ingestion.UnreadableDocumentException;
import io.github.michaelsibony.docassistant.ingestion.UnsupportedDocumentException;
import io.github.michaelsibony.docassistant.llm.LlmUnavailableException;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Toutes les erreurs sortent au format {@code application/problem+json} (RFC 9457), avec un
 * champ {@code code} stable sur lequel un client peut s'appuyer. Jamais de trace serveur.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(DocumentNotFoundException.class)
    ProblemDetail notFound(DocumentNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "Document introuvable", e.getMessage(), "document_introuvable");
    }

    @ExceptionHandler(DuplicateDocumentException.class)
    ProblemDetail duplicate(DuplicateDocumentException e) {
        return problem(HttpStatus.CONFLICT, "Document déjà déposé", e.getMessage(), "document_en_double");
    }

    @ExceptionHandler(UnsupportedDocumentException.class)
    ProblemDetail unsupported(UnsupportedDocumentException e) {
        return problem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Format non pris en charge", e.getMessage(),
                "format_non_pris_en_charge");
    }

    @ExceptionHandler(UnreadableDocumentException.class)
    ProblemDetail unreadable(UnreadableDocumentException e) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "Document inexploitable", e.getMessage(), "document_illisible");
    }

    @ExceptionHandler(LlmUnavailableException.class)
    ProblemDetail llmUnavailable(LlmUnavailableException e) {
        log.warn("Fournisseur de modèle indisponible : {}", e.getMessage());
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Service de génération indisponible",
                "Le fournisseur de modèle de langage ne répond pas. Réessayez dans un instant.",
                "fournisseur_indisponible");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = e.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(FieldError::getField,
                        f -> f.getDefaultMessage() == null ? "invalide" : f.getDefaultMessage(),
                        (first, second) -> first));
        ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "Requête invalide",
                "Certains champs ne respectent pas le format attendu", "validation");
        body.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception e) {
        log.error("Erreur inattendue", e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur interne",
                "Une erreur inattendue est survenue", "erreur_interne");
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail, String code) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setProperty("code", code);
        return problem;
    }
}
