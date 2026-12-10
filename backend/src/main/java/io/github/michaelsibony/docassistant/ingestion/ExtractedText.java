package io.github.michaelsibony.docassistant.ingestion;

import java.util.List;
import java.util.stream.Collectors;

/** Le texte extrait d'un fichier, page par page pour un PDF, en un seul bloc pour un fichier texte. */
public record ExtractedText(DocumentFormat format, List<Page> pages) {

    /** @param number numéro de page à partir de 1, {@code null} pour un fichier texte */
    public record Page(Integer number, String text) {
    }

    public ExtractedText {
        pages = List.copyOf(pages);
    }

    public boolean isBlank() {
        return pages.stream().allMatch(p -> p.text().isBlank());
    }

    public String fullText() {
        return pages.stream().map(Page::text).collect(Collectors.joining("\n"));
    }

    public int pageCount() {
        return format == DocumentFormat.PDF ? pages.size() : 1;
    }
}
