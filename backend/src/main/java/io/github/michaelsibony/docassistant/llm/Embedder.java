package io.github.michaelsibony.docassistant.llm;

import java.util.List;

/** Transforme un texte en vecteur normé. Le reste de l'application ne connaît que ce contrat. */
public interface Embedder {

    float[] embed(String text);

    default List<float[]> embedAll(List<String> texts) {
        return texts.stream().map(this::embed).toList();
    }

    int dimensions();

    /** Nom affiché dans les réponses de l'API, pour savoir quel modèle a travaillé. */
    String name();
}
