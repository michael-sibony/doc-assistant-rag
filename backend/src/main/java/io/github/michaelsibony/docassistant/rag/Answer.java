package io.github.michaelsibony.docassistant.rag;

import java.util.List;

/** Résultat d'une question : une réponse sourcée, ou un refus motivé quand les documents ne suffisent pas. */
public sealed interface Answer {

    List<Source> sources();

    String generator();

    record Answered(String text, List<Source> sources, String generator) implements Answer {
    }

    record NotFound(String reason, List<Source> sources, String generator) implements Answer {
    }
}
