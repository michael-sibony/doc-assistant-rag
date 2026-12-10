/**
 * Réécriture fidèle de TextNormalizer.java : mêmes mots vides, même racine grossière.
 * Le test hashing-embedder.spec.ts relit le jeu de données des tests Java pour le vérifier.
 */

const MARKS = /\p{M}+/gu;
const NON_ALPHANUMERIC = /[^a-z0-9]+/;
const DIGITS_ONLY = /^\d+$/;
const STEM_LENGTH = 6;

export const STOP_WORDS: ReadonlySet<string> = new Set([
  'ai', 'au', 'aux', 'avec', 'avoir', 'ca', 'ce', 'ceci', 'cela', 'ces', 'cet', 'cette',
  'combien', 'comment', 'dans', 'de', 'des', 'du', 'elle', 'elles', 'en', 'est', 'et',
  'ete', 'etre', 'eu', 'il', 'ils', 'je', 'la', 'le', 'les', 'leur', 'leurs', 'lui', 'ma',
  'mais', 'me', 'mes', 'mon', 'ne', 'nos', 'notre', 'nous', 'on', 'ont', 'ou', 'par', 'pas',
  'pour', 'pourquoi', 'qu', 'quand', 'que', 'quel', 'quelle', 'quelles', 'quels', 'qui',
  'quoi', 'sa', 'se', 'ses', 'si', 'son', 'sont', 'sur', 'ta', 'te', 'tes', 'ton', 'tu',
  'un', 'une', 'vos', 'votre', 'vous',
]);

/** Minuscules sans accents : « Échéance » devient « echeance ». */
export function fold(text: string): string {
  const lower = text.toLowerCase().replaceAll('œ', 'oe').replaceAll('æ', 'ae');
  return lower.normalize('NFD').replace(MARKS, '');
}

/** Termes significatifs du texte, dans l'ordre, doublons compris. */
export function terms(text: string): string[] {
  const result: string[] = [];
  for (const token of fold(text).split(NON_ALPHANUMERIC)) {
    if (token.length >= 2 && !STOP_WORDS.has(token)) {
      result.push(stem(token));
    }
  }
  return result;
}

export function stem(token: string): string {
  if (DIGITS_ONLY.test(token)) {
    return token;
  }
  let result = token;
  if (result.length > 3 && (result.endsWith('s') || result.endsWith('x'))) {
    result = result.slice(0, -1);
  }
  return result.length > STEM_LENGTH ? result.slice(0, STEM_LENGTH) : result;
}
