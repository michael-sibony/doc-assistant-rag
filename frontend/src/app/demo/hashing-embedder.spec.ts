import fixture from '../../../../backend/src/test/resources/fixtures/hashing-embedder.json';
import { HashingEmbedder, cosine, isZero } from './hashing-embedder';
import { fold, terms } from './text-normalizer';

/**
 * Ce jeu de données est produit et vérifié par les tests Java (HashingEmbedderTest).
 * S'il passe ici aussi, la démonstration calcule exactement ce que calcule le backend.
 */
describe('HashingEmbedder (parité avec Java)', () => {
  const embedder = new HashingEmbedder(fixture.dimensions);

  for (const testCase of fixture.cases) {
    it(`reproduit termes et vecteur : « ${testCase.text || '(texte vide)'} »`, () => {
      expect(terms(testCase.text)).toEqual(testCase.terms);
      const vector = embedder.embed(testCase.text);
      const expected = testCase.vector as Record<string, number>;
      vector.forEach((value, index) => {
        expect(value).toBeCloseTo(expected[String(index)] ?? 0, 6);
      });
    });
  }

  it('produit des vecteurs normés et rapproche les textes qui partagent leur vocabulaire', () => {
    const question = embedder.embed('Quel est le préavis de résiliation du contrat ?');
    const relevant = embedder.embed('Chaque partie peut résilier le contrat avec un préavis de 3 mois.');
    const unrelated = embedder.embed('Panneaux de contreplaqué bouleau de 18 mm.');

    expect(cosine(question, question)).toBeCloseTo(1, 6);
    expect(cosine(question, relevant)).toBeGreaterThan(cosine(question, unrelated) + 0.2);
    expect(isZero(embedder.embed('Qui ? Quand ?'))).toBe(true);
  });

  it('retire accents et ligatures comme TextNormalizer.java', () => {
    expect(fold('Échéance des ŒUVRES à Noël')).toBe('echeance des oeuvres a noel');
  });
});
