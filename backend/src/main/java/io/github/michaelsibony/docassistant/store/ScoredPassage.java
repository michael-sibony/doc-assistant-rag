package io.github.michaelsibony.docassistant.store;

import io.github.michaelsibony.docassistant.document.DocumentType;
import io.github.michaelsibony.docassistant.document.Passage;

/** Un passage retrouvé par la recherche, avec sa similarité cosinus à la question. */
public record ScoredPassage(Passage passage, String documentTitle, DocumentType documentType, double score) {
}
