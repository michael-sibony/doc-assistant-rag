package io.github.michaelsibony.docassistant.store;

import io.github.michaelsibony.docassistant.ingestion.Chunk;

/** Un passage prêt à être indexé : son texte et son vecteur. */
public record EmbeddedChunk(Chunk chunk, float[] embedding) {
}
