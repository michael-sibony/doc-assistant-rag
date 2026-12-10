package io.github.michaelsibony.docassistant.document;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Un document déposé, sans son texte : le texte vit dans ses passages. */
public record Document(
        UUID id,
        String title,
        DocumentType type,
        String fileName,
        String mediaType,
        long sizeBytes,
        int pageCount,
        int passageCount,
        String contentHash,
        Instant createdAt) {

    public Document {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(contentHash, "contentHash");
        Objects.requireNonNull(createdAt, "createdAt");
    }

    public Document withPassageCount(int count) {
        return new Document(id, title, type, fileName, mediaType, sizeBytes, pageCount, count, contentHash, createdAt);
    }
}
