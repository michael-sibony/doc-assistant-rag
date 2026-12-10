-- Documents déposés et passages vectorisés.
-- La dimension des vecteurs vient de la configuration (app.llm.embedding-dimensions)
-- via un paramètre Flyway : changer de modèle d'embeddings impose une réindexation.

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE document (
    id           UUID PRIMARY KEY,
    title        VARCHAR(255) NOT NULL,
    type         VARCHAR(20)  NOT NULL CHECK (type IN ('INVOICE', 'CONTRACT', 'OTHER')),
    file_name    VARCHAR(255) NOT NULL,
    media_type   VARCHAR(100) NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    page_count   INT          NOT NULL,
    -- Empreinte SHA-256 du fichier : le même fichier déposé deux fois est refusé.
    content_hash CHAR(64)     NOT NULL UNIQUE,
    created_at   TIMESTAMPTZ  NOT NULL
);

CREATE TABLE passage (
    id          UUID PRIMARY KEY,
    document_id UUID NOT NULL REFERENCES document (id) ON DELETE CASCADE,
    position    INT  NOT NULL,
    page        INT,
    content     TEXT NOT NULL,
    embedding   vector(${embeddingDimensions}) NOT NULL,
    UNIQUE (document_id, position)
);

-- Recherche approchée des plus proches voisins en distance cosinus.
CREATE INDEX passage_embedding_hnsw ON passage USING hnsw (embedding vector_cosine_ops);
