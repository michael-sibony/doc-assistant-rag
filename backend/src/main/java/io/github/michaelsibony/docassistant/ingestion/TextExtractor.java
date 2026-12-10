package io.github.michaelsibony.docassistant.ingestion;

import io.github.michaelsibony.docassistant.ingestion.ExtractedText.Page;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

/** Extrait le texte d'un PDF (page par page, avec PDFBox) ou d'un fichier texte. */
@Component
public class TextExtractor {

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");
    private static final char BYTE_ORDER_MARK = 0xFEFF;
    private static final char NO_BREAK_SPACE = 0x00A0;
    private static final char NARROW_NO_BREAK_SPACE = 0x202F;

    public ExtractedText extract(String fileName, String declaredMediaType, byte[] content) {
        if (content.length == 0) {
            throw new UnreadableDocumentException("Le fichier est vide");
        }
        DocumentFormat format = DocumentFormat.detect(fileName, declaredMediaType, content);
        ExtractedText text = switch (format) {
            case PDF -> extractPdf(content);
            case TEXT -> new ExtractedText(DocumentFormat.TEXT, List.of(new Page(null, clean(decode(content)))));
        };
        if (text.isBlank()) {
            throw new UnreadableDocumentException(format == DocumentFormat.PDF
                    ? "Aucun texte extractible : ce PDF est sans doute une image numérisée (OCR non pris en charge)"
                    : "Le fichier ne contient aucun texte");
        }
        return text;
    }

    private static ExtractedText extractPdf(byte[] content) {
        try (PDDocument pdf = Loader.loadPDF(content)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            List<Page> pages = new ArrayList<>();
            for (int number = 1; number <= pdf.getNumberOfPages(); number++) {
                stripper.setStartPage(number);
                stripper.setEndPage(number);
                pages.add(new Page(number, clean(stripper.getText(pdf))));
            }
            return new ExtractedText(DocumentFormat.PDF, pages);
        } catch (InvalidPasswordException e) {
            throw new UnreadableDocumentException("Ce PDF est protégé par un mot de passe", e);
        } catch (IOException e) {
            throw new UnreadableDocumentException("Ce PDF est illisible ou corrompu", e);
        }
    }

    /** UTF-8 strict d'abord ; à défaut, Windows-1252, l'encodage des fichiers texte produits sous Windows. */
    static String decode(byte[] content) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(content))
                    .toString();
            return !text.isEmpty() && text.charAt(0) == BYTE_ORDER_MARK ? text.substring(1) : text;
        } catch (CharacterCodingException e) {
            return new String(content, WINDOWS_1252);
        }
    }

    /** Fins de ligne unifiées, espaces insécables (fréquentes dans les montants : « 5 160,00 € ») ramenées à l'espace. */
    static String clean(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n').replace(NO_BREAK_SPACE, ' ').replace(NARROW_NO_BREAK_SPACE, ' ');
    }
}
