package io.github.michaelsibony.docassistant.document;

import java.util.UUID;

/**
 * Un passage indexé : l'unité que la recherche vectorielle retrouve et que les réponses citent.
 *
 * @param position rang du passage dans le document, à partir de 0
 * @param page     page d'origine pour un PDF, {@code null} pour un fichier texte
 */
public record Passage(UUID id, UUID documentId, int position, Integer page, String content) {
}
