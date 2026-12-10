package io.github.michaelsibony.docassistant.ingestion;

/** Le format du fichier n'est pas pris en charge (HTTP 415). */
public class UnsupportedDocumentException extends RuntimeException {

    public UnsupportedDocumentException(String message) {
        super(message);
    }
}
