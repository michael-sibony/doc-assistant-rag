import questions from '../../../../backend/src/test/resources/fixtures/questions.json';
import { DemoEngine, DemoError, defaultTitle, guessType } from './demo-engine';
import { SAMPLE_DOCUMENTS } from './sample-documents.generated';

interface GoldenQuestion {
  question: string;
  status: 'ANSWERED' | 'NOT_FOUND';
  document?: string;
  contains?: string;
}

function seededEngine(): DemoEngine {
  const engine = new DemoEngine(() => new Date('2026-12-01T10:00:00Z'));
  for (const sample of SAMPLE_DOCUMENTS) {
    engine.ingestText(sample.fileName, sample.text, null);
  }
  return engine;
}

/**
 * Les questions de référence des tests de bout en bout Java (fixtures/questions.json) :
 * la démonstration doit donner la même réponse, tirée du même document, que le backend.
 */
describe('DemoEngine (questions de référence partagées avec le backend)', () => {
  const engine = seededEngine();

  for (const golden of questions as GoldenQuestion[]) {
    it(golden.question, () => {
      const answer = engine.ask({ question: golden.question });

      expect(answer.status).toBe(golden.status);
      if (golden.status === 'ANSWERED') {
        expect(answer.answer).toContain(golden.contains);
        expect(answer.answer).toMatch(/\[\d\]/);
        expect(answer.sources.find((s) => s.cited)?.documentTitle).toBe(golden.document);
      } else {
        expect(answer.sources).toEqual([]);
      }
    });
  }
});

describe('DemoEngine', () => {
  it('indexe les six documents de la PME fictive avec leur type', () => {
    const documents = seededEngine().list();

    expect(documents).toHaveLength(6);
    expect(documents.filter((d) => d.type === 'INVOICE')).toHaveLength(3);
    expect(documents.filter((d) => d.type === 'CONTRACT')).toHaveLength(3);
  });

  it('rend un document déposé interrogeable, puis l’oublie après suppression', () => {
    const engine = seededEngine();
    const document = engine.ingestText(
      'bon-de-commande.txt',
      'Bon de commande BC-77 pour des escaliers en frêne.\nLe délai de livraison des escaliers est de 6 semaines après acompte.',
      null,
    );

    const answer = engine.ask({ question: 'Quel est le délai de livraison des escaliers ?' });
    expect(answer.status).toBe('ANSWERED');
    expect(answer.answer).toContain('6 semaines');
    expect(answer.sources[0].documentId).toBe(document.id);
    expect(engine.passage(document.id, 0).content).toContain('6 semaines');

    engine.delete(document.id);
    expect(engine.ask({ question: 'Quel est le délai de livraison des escaliers ?' }).sources.map((s) => s.documentId)).not.toContain(document.id);
  });

  it('refuse un contenu déjà déposé et un fichier vide', () => {
    const engine = seededEngine();
    const sample = SAMPLE_DOCUMENTS[0];

    expect(() => engine.ingestText('copie.txt', sample.text, null)).toThrowError(DemoError);
    expect(() => engine.ingestText('vide.txt', '   ', null)).toThrowError(/aucun texte/);
  });

  it('restreint la recherche au type demandé', () => {
    const answer = seededEngine().ask({ question: 'Quel est le prix annuel ?', documentType: 'INVOICE' });

    expect(answer.sources.every((s) => s.documentType === 'INVOICE')).toBe(true);
  });

  it('ne cherche pas quand la question ne contient aucun terme utile', () => {
    const answer = seededEngine().ask({ question: 'Qui ? Quand ?' });

    expect(answer.status).toBe('NOT_FOUND');
    expect(answer.sources).toEqual([]);
  });

  it('devine titre et type comme le backend', () => {
    expect(defaultTitle('note.txt', '\n  Facture F-1 de test  \nTotal')).toBe('Facture F-1 de test');
    expect(defaultTitle('compte-rendu.txt', 'x')).toBe('compte-rendu');
    expect(guessType('scan.txt', 'Avenant n° 2 au contrat')).toBe('CONTRACT');
    expect(guessType('FACTURE-03.txt', 'peu importe')).toBe('INVOICE');
  });
});
