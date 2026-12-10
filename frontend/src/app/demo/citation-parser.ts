/** Réécriture fidèle de CitationParser.java : renvois [n] relevés, renvois inventés retirés. */

const CITATION = /(\s*)\[(\d+(?:\s*,\s*\d+)*)\]/g;

export interface ParsedAnswer {
  text: string;
  cited: number[];
}

export function parseCitations(text: string, passageCount: number): ParsedAnswer {
  const cited: number[] = [];
  const cleaned = text.replace(CITATION, (_match, space: string, numbers: string) => {
    const valid = numbers
      .split(',')
      .map((n) => Number.parseInt(n.trim(), 10))
      .filter((n) => n >= 1 && n <= passageCount);
    for (const n of valid) {
      if (!cited.includes(n)) {
        cited.push(n);
      }
    }
    return valid.length === 0 ? '' : `${space}[${valid.join(', ')}]`;
  });
  return { text: cleaned.trim(), cited };
}

/** Découpe une réponse en morceaux de texte et en renvois cliquables. */
export type AnswerSegment = { kind: 'text'; text: string } | { kind: 'citation'; numbers: number[] };

export function answerSegments(text: string): AnswerSegment[] {
  const segments: AnswerSegment[] = [];
  let last = 0;
  for (const match of text.matchAll(/\[(\d+(?:\s*,\s*\d+)*)\]/g)) {
    const start = match.index ?? 0;
    if (start > last) {
      segments.push({ kind: 'text', text: text.slice(last, start) });
    }
    segments.push({
      kind: 'citation',
      numbers: match[1].split(',').map((n) => Number.parseInt(n.trim(), 10)),
    });
    last = start + match[0].length;
  }
  if (last < text.length) {
    segments.push({ kind: 'text', text: text.slice(last) });
  }
  return segments;
}
