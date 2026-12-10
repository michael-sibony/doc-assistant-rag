package io.github.michaelsibony.docassistant.store;

import io.github.michaelsibony.docassistant.document.Document;
import io.github.michaelsibony.docassistant.document.DocumentType;
import io.github.michaelsibony.docassistant.document.DuplicateDocumentException;
import io.github.michaelsibony.docassistant.document.Passage;
import io.github.michaelsibony.docassistant.llm.Vectors;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stockage PostgreSQL + pgvector. La recherche trie par distance cosinus ({@code <=>}),
 * servie par l'index HNSW créé dans la migration {@code V1__schema.sql}.
 */
@Repository
@ConditionalOnProperty(name = "app.store", havingValue = "postgres", matchIfMissing = true)
public class PgVectorDocumentStore implements DocumentStore {

    private static final String SELECT_DOCUMENT = """
            SELECT d.id, d.title, d.type, d.file_name, d.media_type, d.size_bytes, d.page_count,
                   d.content_hash, d.created_at,
                   (SELECT count(*) FROM passage p WHERE p.document_id = d.id) AS passage_count
            FROM document d
            """;

    private final JdbcClient jdbc;
    private final JdbcTemplate jdbcTemplate;

    public PgVectorDocumentStore(JdbcClient jdbc, JdbcTemplate jdbcTemplate) {
        this.jdbc = jdbc;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional
    public Document save(Document document, List<EmbeddedChunk> chunks) {
        try {
            jdbc.sql("""
                            INSERT INTO document (id, title, type, file_name, media_type, size_bytes, page_count,
                                                  content_hash, created_at)
                            VALUES (:id, :title, :type, :fileName, :mediaType, :sizeBytes, :pageCount,
                                    :contentHash, :createdAt)
                            """)
                    .param("id", document.id())
                    .param("title", document.title())
                    .param("type", document.type().name())
                    .param("fileName", document.fileName())
                    .param("mediaType", document.mediaType())
                    .param("sizeBytes", document.sizeBytes())
                    .param("pageCount", document.pageCount())
                    .param("contentHash", document.contentHash())
                    .param("createdAt", document.createdAt().atOffset(ZoneOffset.UTC))
                    .update();
        } catch (DuplicateKeyException e) {
            // Deux dépôts simultanés du même fichier : la contrainte d'unicité tranche.
            throw new DuplicateDocumentException(document.fileName());
        }
        jdbcTemplate.batchUpdate("""
                        INSERT INTO passage (id, document_id, position, page, content, embedding)
                        VALUES (?, ?, ?, ?, ?, CAST(? AS vector))
                        """,
                chunks, 100, (ps, c) -> {
                    ps.setObject(1, UUID.randomUUID());
                    ps.setObject(2, document.id());
                    ps.setInt(3, c.chunk().position());
                    if (c.chunk().page() == null) {
                        ps.setNull(4, Types.INTEGER);
                    } else {
                        ps.setInt(4, c.chunk().page());
                    }
                    ps.setString(5, c.chunk().text());
                    ps.setString(6, Vectors.toPgVector(c.embedding()));
                });
        return document.withPassageCount(chunks.size());
    }

    @Override
    public Optional<Document> findById(UUID id) {
        return jdbc.sql(SELECT_DOCUMENT + " WHERE d.id = :id")
                .param("id", id)
                .query(PgVectorDocumentStore::mapDocument)
                .optional();
    }

    @Override
    public boolean existsByContentHash(String contentHash) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM document WHERE content_hash = :hash)")
                .param("hash", contentHash)
                .query(Boolean.class)
                .single();
    }

    @Override
    public List<Document> findAll() {
        return jdbc.sql(SELECT_DOCUMENT + " ORDER BY d.created_at DESC, d.title")
                .query(PgVectorDocumentStore::mapDocument)
                .list();
    }

    @Override
    public long count() {
        return jdbc.sql("SELECT count(*) FROM document").query(Long.class).single();
    }

    @Override
    @Transactional
    public boolean delete(UUID id) {
        return jdbc.sql("DELETE FROM document WHERE id = :id").param("id", id).update() > 0;
    }

    @Override
    public Optional<Passage> findPassage(UUID documentId, int position) {
        return jdbc.sql("""
                        SELECT id, document_id, position, page, content
                        FROM passage WHERE document_id = :documentId AND position = :position
                        """)
                .param("documentId", documentId)
                .param("position", position)
                .query((rs, n) -> mapPassage(rs))
                .optional();
    }

    @Override
    public List<ScoredPassage> search(float[] query, int limit, DocumentType type) {
        String filter = type == null ? "" : "WHERE d.type = :type";
        var statement = jdbc.sql("""
                        SELECT p.id, p.document_id, p.position, p.page, p.content, d.title, d.type,
                               1 - (p.embedding <=> CAST(:query AS vector)) AS score
                        FROM passage p
                        JOIN document d ON d.id = p.document_id
                        %s
                        ORDER BY p.embedding <=> CAST(:query AS vector)
                        LIMIT :limit
                        """.formatted(filter))
                .param("query", Vectors.toPgVector(query))
                .param("limit", limit);
        if (type != null) {
            statement = statement.param("type", type.name());
        }
        return statement.query((rs, n) -> new ScoredPassage(
                        mapPassage(rs),
                        rs.getString("title"),
                        DocumentType.valueOf(rs.getString("type")),
                        rs.getDouble("score")))
                .list();
    }

    private static Document mapDocument(ResultSet rs, int rowNum) throws SQLException {
        return new Document(
                rs.getObject("id", UUID.class),
                rs.getString("title"),
                DocumentType.valueOf(rs.getString("type")),
                rs.getString("file_name"),
                rs.getString("media_type"),
                rs.getLong("size_bytes"),
                rs.getInt("page_count"),
                rs.getInt("passage_count"),
                rs.getString("content_hash"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static Passage mapPassage(ResultSet rs) throws SQLException {
        return new Passage(
                rs.getObject("id", UUID.class),
                rs.getObject("document_id", UUID.class),
                rs.getInt("position"),
                rs.getObject("page", Integer.class),
                rs.getString("content"));
    }
}
