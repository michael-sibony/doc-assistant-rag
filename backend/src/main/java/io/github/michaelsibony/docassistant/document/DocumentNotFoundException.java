package io.github.michaelsibony.docassistant.document;

import java.util.UUID;

public class DocumentNotFoundException extends RuntimeException {

    public DocumentNotFoundException(UUID id) {
        super("Aucun document avec l'identifiant " + id);
    }

    public DocumentNotFoundException(UUID id, int position) {
        super("Le document " + id + " n'a pas de passage n° " + position);
    }
}
