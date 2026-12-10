package io.github.michaelsibony.docassistant.document;

public class DuplicateDocumentException extends RuntimeException {

    public DuplicateDocumentException(String fileName) {
        super("Le fichier « " + fileName + " » a déjà été déposé (contenu identique)");
    }
}
