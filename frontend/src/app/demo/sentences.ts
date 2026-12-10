/** Réécriture fidèle de Sentences.java : lignes de facture et phrases, lignes de PDF recollées. */

const WHITESPACE = /[ \t]+/g;
const SENTENCE_END = /(?<=[.!?])\s+(?=[\p{Lu}\d«(])/u;
const LOWERCASE_START = /^\p{Ll}/u;
const LINE_BREAK = /\r\n|\r|\n/;

export function splitSentences(text: string): string[] {
  const segments: string[] = [];
  for (const line of reflow(text)) {
    for (const sentence of line.split(SENTENCE_END)) {
      const stripped = sentence.trim();
      if (stripped) {
        segments.push(stripped);
      }
    }
  }
  return segments;
}

function reflow(text: string): string[] {
  const lines: string[] = [];
  let current = '';
  const flush = () => {
    if (current) {
      lines.push(current);
      current = '';
    }
  };
  for (const raw of text.split(LINE_BREAK)) {
    const line = raw.replace(WHITESPACE, ' ').trim();
    if (!line) {
      flush();
      continue;
    }
    const continuation =
      current !== '' && !'.!?:;'.includes(current.at(-1) ?? '') && LOWERCASE_START.test(line);
    if (continuation) {
      current += ' ' + line;
    } else {
      flush();
      current = line;
    }
  }
  flush();
  return lines;
}
