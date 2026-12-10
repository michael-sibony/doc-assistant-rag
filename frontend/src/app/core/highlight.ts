import { terms } from '../demo/text-normalizer';

export interface HighlightPart {
  text: string;
  hit: boolean;
}

const WORDS = /([\p{L}\p{N}]+)/u;

/** Découpe un passage en morceaux, en marquant les mots qui correspondent à un terme de la question. */
export function highlightTerms(text: string, question: string): HighlightPart[] {
  const wanted = new Set(terms(question));
  return text
    .split(WORDS)
    .filter((part) => part !== '')
    .map((part) => {
      const [term] = terms(part);
      return { text: part, hit: term !== undefined && wanted.has(term) };
    });
}
