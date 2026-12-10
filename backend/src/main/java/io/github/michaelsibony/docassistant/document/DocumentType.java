package io.github.michaelsibony.docassistant.document;

import io.github.michaelsibony.docassistant.llm.TextNormalizer;

public enum DocumentType {
    INVOICE,
    CONTRACT,
    OTHER;

    private static final int HEAD_LENGTH = 400;

    /**
     * Devine le type quand l'utilisateur ne l'a pas précisé : le nom du fichier d'abord,
     * puis le début du texte, là où figure presque toujours l'intitulé du document.
     */
    public static DocumentType guess(String fileName, String text) {
        DocumentType fromName = fromKeywords(TextNormalizer.fold(fileName == null ? "" : fileName));
        if (fromName != OTHER) {
            return fromName;
        }
        String head = text == null ? "" : text.substring(0, Math.min(text.length(), HEAD_LENGTH));
        return fromKeywords(TextNormalizer.fold(head));
    }

    private static DocumentType fromKeywords(String folded) {
        if (folded.contains("facture") || folded.contains("invoice")) {
            return INVOICE;
        }
        if (folded.contains("contrat") || folded.contains("avenant") || folded.contains("conditions generales")) {
            return CONTRACT;
        }
        return OTHER;
    }
}
