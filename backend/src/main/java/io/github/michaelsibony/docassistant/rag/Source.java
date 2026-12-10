package io.github.michaelsibony.docassistant.rag;

import io.github.michaelsibony.docassistant.document.DocumentType;
import java.util.UUID;

/**
 * Un passage consulté pour répondre.
 *
 * @param number numéro utilisé dans le texte de la réponse : [1], [2]...
 * @param cited  {@code true} si la réponse s'appuie explicitement sur ce passage
 */
public record Source(
        int number,
        UUID documentId,
        String documentTitle,
        DocumentType documentType,
        int position,
        Integer page,
        String excerpt,
        double score,
        boolean cited) {
}
