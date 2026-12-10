package io.github.michaelsibony.docassistant.rag;

import io.github.michaelsibony.docassistant.document.DocumentType;

/**
 * @param documentType restreint la recherche à un type de document, {@code null} pour tous
 * @param topK         nombre de passages à consulter, {@code null} pour la valeur configurée
 */
public record Question(String text, DocumentType documentType, Integer topK) {
}
