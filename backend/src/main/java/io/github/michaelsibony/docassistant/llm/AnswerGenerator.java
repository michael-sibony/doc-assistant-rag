package io.github.michaelsibony.docassistant.llm;

import io.github.michaelsibony.docassistant.store.ScoredPassage;
import java.util.List;

/** Rédige une réponse à partir des passages retrouvés, numérotés à partir de 1 dans l'ordre de la liste. */
public interface AnswerGenerator {

    Generation generate(String question, List<ScoredPassage> passages);

    /** Nom affiché dans les réponses de l'API, pour savoir quel modèle a travaillé. */
    String name();
}
