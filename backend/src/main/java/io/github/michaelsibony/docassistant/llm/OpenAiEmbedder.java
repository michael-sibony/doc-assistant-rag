package io.github.michaelsibony.docassistant.llm;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Embeddings par une API compatible OpenAI. Les textes partent par lots ; les lots partent en
 * parallèle, un fil virtuel chacun : ce sont des attentes réseau, pas du calcul.
 */
public final class OpenAiEmbedder implements Embedder {

    static final int BATCH_SIZE = 64;

    private final OpenAiCompatibleClient client;
    private final int dimensions;
    private final String model;

    public OpenAiEmbedder(OpenAiCompatibleClient client, int dimensions, String model) {
        this.client = client;
        this.dimensions = dimensions;
        this.model = model;
    }

    @Override
    public float[] embed(String text) {
        return embedAll(List.of(text)).getFirst();
    }

    @Override
    public List<float[]> embedAll(List<String> texts) {
        if (texts.isEmpty()) {
            return List.of();
        }
        List<float[]> vectors = new ArrayList<>(texts.size());
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<List<float[]>>> batches = new ArrayList<>();
            for (int start = 0; start < texts.size(); start += BATCH_SIZE) {
                List<String> batch = texts.subList(start, Math.min(start + BATCH_SIZE, texts.size()));
                batches.add(executor.submit(() -> client.embed(batch)));
            }
            for (Future<List<float[]>> batch : batches) {
                vectors.addAll(await(batch));
            }
        }
        return vectors.stream().map(this::checked).toList();
    }

    private float[] checked(float[] vector) {
        if (vector.length != dimensions) {
            throw new IllegalStateException("Le modèle " + model + " renvoie " + vector.length
                    + " dimensions au lieu de " + dimensions + " : vérifiez app.llm.embedding-dimensions");
        }
        return Vectors.normalize(vector);
    }

    private static <T> T await(Future<T> future) {
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmUnavailableException("Calcul des embeddings interrompu", e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new LlmUnavailableException("Échec du calcul des embeddings", e.getCause());
        }
    }

    @Override
    public int dimensions() {
        return dimensions;
    }

    @Override
    public String name() {
        return model;
    }
}
