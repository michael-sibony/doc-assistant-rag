package io.github.michaelsibony.docassistant.ingestion;

/**
 * Un morceau de texte destiné à devenir un passage indexé.
 *
 * @param position rang dans le document, à partir de 0
 * @param page     page d'origine, {@code null} pour un fichier texte
 */
public record Chunk(int position, Integer page, String text) {
}
