package io.github.michaelsibony.docassistant.llm;

/** Ce que rend un générateur : un texte qui cite ses sources par [n], ou l'aveu que les passages ne suffisent pas. */
public sealed interface Generation {

    record Text(String content) implements Generation {
    }

    record NoAnswer() implements Generation {
    }
}
