package io.github.michaelsibony.docassistant.document;

import io.github.michaelsibony.docassistant.ingestion.Chunk;
import io.github.michaelsibony.docassistant.ingestion.ExtractedText;
import io.github.michaelsibony.docassistant.ingestion.TextChunker;
import io.github.michaelsibony.docassistant.ingestion.TextExtractor;
import io.github.michaelsibony.docassistant.ingestion.UnreadableDocumentException;
import io.github.michaelsibony.docassistant.llm.Embedder;
import io.github.michaelsibony.docassistant.store.DocumentStore;
import io.github.michaelsibony.docassistant.store.EmbeddedChunk;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** Ingestion d'un fichier : extraction, découpage, vectorisation, enregistrement. */
@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);
    private static final int MAX_TITLE_LENGTH = 120;

    /** Le fichier tel que reçu. */
    public record UploadedFile(String fileName, String mediaType, byte[] content) {
    }

    private final DocumentStore store;
    private final TextExtractor extractor;
    private final TextChunker chunker;
    private final Embedder embedder;
    private final Clock clock;

    public DocumentService(DocumentStore store, TextExtractor extractor, TextChunker chunker, Embedder embedder,
            Clock clock) {
        this.store = store;
        this.extractor = extractor;
        this.chunker = chunker;
        this.embedder = embedder;
        this.clock = clock;
    }

    public Document ingest(UploadedFile file, DocumentType requestedType, String requestedTitle) {
        String fileName = safeFileName(file.fileName());
        byte[] content = file.content();
        if (content.length == 0) {
            throw new UnreadableDocumentException("Le fichier est vide");
        }
        // Contrôle rapide avant l'extraction ; la contrainte d'unicité en base reste la garde finale.
        String hash = sha256(content);
        if (store.existsByContentHash(hash)) {
            throw new DuplicateDocumentException(fileName);
        }
        ExtractedText text = extractor.extract(fileName, file.mediaType(), content);
        String title = StringUtils.hasText(requestedTitle) ? truncate(requestedTitle.strip()) : defaultTitle(fileName, text);
        List<Chunk> chunks = chunker.chunk(text);
        List<float[]> vectors = embedder.embedAll(chunks.stream().map(c -> embeddingText(title, c)).toList());
        List<EmbeddedChunk> embedded = IntStream.range(0, chunks.size())
                .mapToObj(i -> new EmbeddedChunk(chunks.get(i), vectors.get(i)))
                .toList();

        Document document = new Document(
                UUID.randomUUID(),
                title,
                requestedType != null ? requestedType : DocumentType.guess(fileName, text.fullText()),
                fileName,
                text.format().mediaType(),
                content.length,
                text.pageCount(),
                0,
                hash,
                clock.instant());
        Document saved = store.save(document, embedded);
        log.info("Document indexé : « {} » ({}, {} passages)", saved.title(), saved.type(), saved.passageCount());
        return saved;
    }

    public List<Document> list() {
        return store.findAll();
    }

    public Document get(UUID id) {
        return store.findById(id).orElseThrow(() -> new DocumentNotFoundException(id));
    }

    public Passage passage(UUID documentId, int position) {
        get(documentId);
        return store.findPassage(documentId, position)
                .orElseThrow(() -> new DocumentNotFoundException(documentId, position));
    }

    public void delete(UUID id) {
        if (!store.delete(id)) {
            throw new DocumentNotFoundException(id);
        }
    }

    /**
     * Le texte vectorisé est le passage précédé du titre du document : le troisième passage
     * d'une facture ne mentionne plus son numéro, mais il doit rester trouvable par ce numéro.
     * Le passage enregistré, lui, reste le texte d'origine.
     */
    static String embeddingText(String title, Chunk chunk) {
        return title + "\n" + chunk.text();
    }

    /** La première ligne du texte si elle a l'allure d'un titre, sinon le nom du fichier. */
    static String defaultTitle(String fileName, ExtractedText text) {
        String firstLine = text.fullText().lines().map(String::strip).filter(l -> !l.isEmpty()).findFirst().orElse("");
        if (firstLine.length() >= 3 && firstLine.length() <= MAX_TITLE_LENGTH) {
            return firstLine;
        }
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        return base.isBlank() ? "Document sans titre" : truncate(base);
    }

    /** Le nom seul, sans chemin : certains navigateurs envoient le chemin complet. */
    static String safeFileName(String fileName) {
        if (!StringUtils.hasText(fileName)) {
            return "document";
        }
        String name = fileName.substring(Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\')) + 1).strip();
        if (name.isEmpty()) {
            return "document";
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private static String truncate(String title) {
        return title.length() <= MAX_TITLE_LENGTH ? title : title.substring(0, MAX_TITLE_LENGTH - 1) + "…";
    }

    static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 est garanti par la JVM", e);
        }
    }
}
