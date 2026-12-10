import { splitSentences } from './sentences';

/** Réécriture fidèle de TextChunker.java : passages bornés, frontières de phrases, recouvrement. */

export interface Page {
  number: number | null;
  text: string;
}

export interface Chunk {
  position: number;
  page: number | null;
  text: string;
}

export class TextChunker {
  constructor(
    private readonly maxChars = 800,
    private readonly overlapChars = 150,
  ) {
    if (maxChars < 50) {
      throw new Error('Un passage doit pouvoir contenir au moins 50 caractères');
    }
    if (overlapChars < 0 || overlapChars * 2 > maxChars) {
      throw new Error('Le recouvrement doit être compris entre 0 et la moitié de la taille');
    }
  }

  chunk(pages: Page[]): Chunk[] {
    const chunks: Chunk[] = [];
    for (const page of pages) {
      let current: string[] = [];
      let length = 0;
      for (const unit of this.units(page.text)) {
        if (current.length > 0 && length + 1 + unit.length > this.maxChars) {
          chunks.push({ position: chunks.length, page: page.number, text: current.join('\n') });
          current = this.overlapTail(current, unit.length);
          length = joinedLength(current);
        }
        length += (current.length === 0 ? 0 : 1) + unit.length;
        current.push(unit);
      }
      if (current.length > 0) {
        chunks.push({ position: chunks.length, page: page.number, text: current.join('\n') });
      }
    }
    return chunks;
  }

  private units(text: string): string[] {
    const units: string[] = [];
    for (const sentence of splitSentences(text)) {
      if (sentence.length <= this.maxChars) {
        units.push(sentence);
      } else {
        units.push(...this.splitLong(sentence));
      }
    }
    return units;
  }

  private splitLong(sentence: string): string[] {
    const pieces: string[] = [];
    let current = '';
    for (let word of sentence.split(' ')) {
      if (current !== '' && current.length + 1 + word.length > this.maxChars) {
        pieces.push(current);
        current = '';
      }
      while (word.length > this.maxChars) {
        pieces.push(word.slice(0, this.maxChars));
        word = word.slice(this.maxChars);
      }
      current = current === '' ? word : `${current} ${word}`;
    }
    if (current !== '') {
      pieces.push(current);
    }
    return pieces;
  }

  private overlapTail(previous: string[], nextLength: number): string[] {
    const tail: string[] = [];
    let length = 0;
    for (let i = previous.length - 1; i >= 0; i--) {
      const candidate = length + previous[i].length + (tail.length === 0 ? 0 : 1);
      if (candidate > this.overlapChars || candidate + 1 + nextLength > this.maxChars) {
        break;
      }
      tail.unshift(previous[i]);
      length = candidate;
    }
    return tail;
  }
}

function joinedLength(parts: string[]): number {
  return parts.length === 0 ? 0 : parts.reduce((sum, p) => sum + p.length, 0) + parts.length - 1;
}
