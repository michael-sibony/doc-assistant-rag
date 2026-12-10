import { terms } from './text-normalizer';

/**
 * Réécriture fidèle de HashingEmbedder.java : hachage FNV-1a 32 bits des termes et des paires
 * de termes, vecteur normé. Les composantes sont stockées en flottants 32 bits, comme en Java,
 * pour que les deux implémentations calculent exactement les mêmes similarités.
 */

const FNV_OFFSET_BASIS = 0x811c9dc5 | 0;
const FNV_PRIME = 0x01000193;
const BIGRAM_WEIGHT = 0.5;

export class HashingEmbedder {
  constructor(readonly dimensions = 384) {}

  embed(text: string): Float32Array {
    const vector = new Float64Array(this.dimensions);
    const list = terms(text);
    for (let i = 0; i < list.length; i++) {
      this.add(vector, list[i], 1);
      if (i + 1 < list.length) {
        this.add(vector, `${list[i]}_${list[i + 1]}`, BIGRAM_WEIGHT);
      }
    }
    return normalize(vector);
  }

  private add(vector: Float64Array, feature: string, weight: number): void {
    const hash = fnv1a(feature);
    const index = (hash >>> 0) % this.dimensions;
    vector[index] += hash >>> 31 === 0 ? weight : -weight;
  }
}

export function fnv1a(feature: string): number {
  let hash = FNV_OFFSET_BASIS;
  for (let i = 0; i < feature.length; i++) {
    hash ^= feature.charCodeAt(i);
    hash = Math.imul(hash, FNV_PRIME);
  }
  return hash | 0;
}

export function normalize(values: Float64Array): Float32Array {
  let sum = 0;
  for (const v of values) {
    sum += v * v;
  }
  const result = new Float32Array(values.length);
  if (sum === 0) {
    return result;
  }
  const norm = Math.sqrt(sum);
  for (let i = 0; i < values.length; i++) {
    result[i] = values[i] / norm;
  }
  return result;
}

export function cosine(a: Float32Array, b: Float32Array): number {
  let dot = 0;
  for (let i = 0; i < a.length; i++) {
    dot += a[i] * b[i];
  }
  return dot;
}

export function isZero(vector: Float32Array): boolean {
  return vector.every((v) => v === 0);
}
