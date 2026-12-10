package io.github.michaelsibony.docassistant.document;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DocumentTypeTest {

    @ParameterizedTest(name = "« {0} » / « {1} » : {2}")
    @CsvSource(delimiter = '|', value = {
        "FACTURE-2026-03.pdf | sans importance                 | INVOICE",
        "scan.pdf            | Facture n° 42                    | INVOICE",
        "cgv.txt             | Conditions générales de vente    | CONTRACT",
        "document.txt        | Avenant n° 2 au contrat          | CONTRACT",
        "compte-rendu.txt    | Réunion de chantier du 3 mars    | OTHER"
    })
    void guessesTypeFromNameThenText(String fileName, String text, DocumentType expected) {
        assertThat(DocumentType.guess(fileName, text)).isEqualTo(expected);
    }
}
