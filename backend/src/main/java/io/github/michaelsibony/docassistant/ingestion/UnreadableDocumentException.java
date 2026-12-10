package io.github.michaelsibony.docassistant.ingestion;

/** Le format est accepté mais le contenu est inexploitable : vide, corrompu, protégé, scanné (HTTP 422). */
public class UnreadableDocumentException extends RuntimeException {

    public UnreadableDocumentException(String message) {
        super(message);
    }

    public UnreadableDocumentException(String message, Throwable cause) {
        super(message, cause);
    }
}
