package io.github.michaelsibony.docassistant.llm;

import java.util.List;

/**
 * Embeddings locaux par hachage des termes (« feature hashing ») : chaque terme et chaque
 * paire de termes consécutifs tombe dans une case du vecteur, avec un signe tiré du hachage.
 *
 * <p>Ce n'est pas un modèle sémantique : deux synonymes ne se rapprochent pas. Mais c'est
 * déterministe, instantané, sans clé ni réseau, et suffisant pour retrouver un passage qui
 * partage le vocabulaire de la question. Les tests et la démonstration tournent dessus ; un
 * vrai modèle d'embeddings se branche par configuration (voir {@link OpenAiEmbedder}).
 */
public final class HashingEmbedder implements Embedder {

    private static final int FNV_OFFSET_BASIS = 0x811c9dc5;
    private static final int FNV_PRIME = 0x01000193;
    private static final double BIGRAM_WEIGHT = 0.5;

    private final int dimensions;

    public HashingEmbedder(int dimensions) {
        if (dimensions < 8) {
            throw new IllegalArgumentException("Au moins 8 dimensions");
        }
        this.dimensions = dimensions;
    }

    @Override
    public float[] embed(String text) {
        double[] vector = new double[dimensions];
        List<String> terms = TextNormalizer.terms(text);
        for (int i = 0; i < terms.size(); i++) {
            add(vector, terms.get(i), 1.0);
            if (i + 1 < terms.size()) {
                add(vector, terms.get(i) + "_" + terms.get(i + 1), BIGRAM_WEIGHT);
            }
        }
        return Vectors.normalize(vector);
    }

    private void add(double[] vector, String feature, double weight) {
        int hash = fnv1a(feature);
        int index = Integer.remainderUnsigned(hash, dimensions);
        vector[index] += (hash >>> 31) == 0 ? weight : -weight;
    }

    /** FNV-1a 32 bits ; les termes ne contiennent que des caractères ASCII [a-z0-9_]. */
    static int fnv1a(String feature) {
        int hash = FNV_OFFSET_BASIS;
        for (int i = 0; i < feature.length(); i++) {
            hash ^= feature.charAt(i);
            hash *= FNV_PRIME;
        }
        return hash;
    }

    @Override
    public int dimensions() {
        return dimensions;
    }

    @Override
    public String name() {
        return "hachage-local";
    }
}
