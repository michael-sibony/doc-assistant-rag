package io.github.michaelsibony.docassistant.ingestion;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

public enum DocumentFormat {
    PDF("application/pdf"),
    TEXT("text/plain");

    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final Set<String> TEXT_EXTENSIONS = Set.of("txt", "md", "text");

    private final String mediaType;

    DocumentFormat(String mediaType) {
        this.mediaType = mediaType;
    }

    public String mediaType() {
        return mediaType;
    }

    /**
     * Le contenu fait foi pour le PDF (signature {@code %PDF-}), quel que soit le nom du fichier.
     * Un fichier texte est reconnu à son extension ou à son type déclaré.
     *
     * @throws UnsupportedDocumentException pour tout autre format
     */
    public static DocumentFormat detect(String fileName, String declaredMediaType, byte[] content) {
        if (content.length >= PDF_MAGIC.length
                && Arrays.equals(Arrays.copyOf(content, PDF_MAGIC.length), PDF_MAGIC)) {
            return PDF;
        }
        String name = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        String extension = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1) : "";
        String media = declaredMediaType == null ? "" : declaredMediaType.toLowerCase(Locale.ROOT);
        if (TEXT_EXTENSIONS.contains(extension) || media.startsWith("text/")) {
            return TEXT;
        }
        if (extension.equals("pdf") || media.equals("application/pdf")) {
            throw new UnreadableDocumentException("Le fichier se présente comme un PDF mais n'en a pas la signature");
        }
        throw new UnsupportedDocumentException(
                "Format non pris en charge : déposez un PDF ou un fichier texte (.txt, .md)");
    }
}
