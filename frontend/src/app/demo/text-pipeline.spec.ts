import { answerSegments, parseCitations } from './citation-parser';
import { extractiveAnswer } from './extractive-answer';
import { splitSentences } from './sentences';
import { TextChunker } from './text-chunker';

describe('splitSentences', () => {
  it('garde les lignes de facture séparées et recolle les lignes coupées d’un PDF', () => {
    expect(splitSentences('Total HT : 4 300,00 €\nTVA 20 % : 860,00 €')).toEqual([
      'Total HT : 4 300,00 €',
      'TVA 20 % : 860,00 €',
    ]);
    expect(splitSentences('Chaque partie peut résilier le contrat en\nrespectant un préavis de 3 mois. Le prix est révisé.')).toEqual([
      'Chaque partie peut résilier le contrat en respectant un préavis de 3 mois.',
      'Le prix est révisé.',
    ]);
  });
});

describe('TextChunker', () => {
  const sentences = Array.from(
    { length: 20 },
    (_, i) => `Phrase numéro ${i + 1} du document, assez longue pour occuper de la place.`,
  ).join(' ');

  it('borne la taille des passages sans couper de phrase', () => {
    const chunks = new TextChunker(300, 0).chunk([{ number: null, text: sentences }]);

    expect(chunks.length).toBeGreaterThan(3);
    for (const chunk of chunks) {
      expect(chunk.text.length).toBeLessThanOrEqual(300);
      expect(chunk.text.startsWith('Phrase numéro')).toBe(true);
    }
  });

  it('fait se recouvrir deux passages voisins', () => {
    const chunks = new TextChunker(300, 150).chunk([{ number: null, text: sentences }]);

    for (let i = 1; i < chunks.length; i++) {
      const previous = chunks[i - 1].text;
      expect(chunks[i].text).toContain(previous.slice(previous.lastIndexOf('Phrase numéro')));
    }
  });
});

describe('parseCitations', () => {
  it('relève les renvois et retire ceux qui ne correspondent à aucun passage', () => {
    expect(parseCitations('Montant de 5 160 € [7]. Échéance le 2 avril [1, 9].', 2)).toEqual({
      text: 'Montant de 5 160 €. Échéance le 2 avril [1].',
      cited: [1],
    });
  });

  it('découpe la réponse en texte et en renvois cliquables', () => {
    expect(answerSegments('Préavis de 3 mois [2]\nPrix [1, 3]')).toEqual([
      { kind: 'text', text: 'Préavis de 3 mois ' },
      { kind: 'citation', numbers: [2] },
      { kind: 'text', text: '\nPrix ' },
      { kind: 'citation', numbers: [1, 3] },
    ]);
  });
});

describe('extractiveAnswer', () => {
  const invoice = {
    documentTitle: 'Facture F-2026-0142 de Menuiserie Exemple',
    content: 'Total HT : 4 300,00 €\nTVA 20 % : 860,00 €\nTotal TTC : 5 160,00 €\nReste à payer : 3 660,00 €',
  };

  it('retient la ligne qui porte le montant demandé', () => {
    expect(extractiveAnswer('Quel est le montant TTC de la facture F-2026-0142 ?', [invoice])).toEqual({
      kind: 'text',
      content: 'Total TTC : 5 160,00 € [1]',
    });
  });

  it('reconnaît qu’aucune phrase ne répond', () => {
    expect(extractiveAnswer('Quelle est la recette de la tarte aux pommes ?', [invoice])).toEqual({
      kind: 'no-answer',
    });
  });
});
