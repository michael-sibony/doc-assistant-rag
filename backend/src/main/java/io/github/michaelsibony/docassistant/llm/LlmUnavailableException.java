package io.github.michaelsibony.docassistant.llm;

/** Le fournisseur de modèle ne répond pas, ou répond mal (HTTP 503 côté API). */
public class LlmUnavailableException extends RuntimeException {

    public LlmUnavailableException(String message) {
        super(message);
    }

    public LlmUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
