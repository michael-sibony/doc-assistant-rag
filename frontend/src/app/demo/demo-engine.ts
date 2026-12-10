import { AnswerResponse, DocumentSummary, DocumentType, PassageResponse, QuestionRequest, Source } from '../core/models';
import { parseCitations } from './citation-parser';
import { extractiveAnswer } from './extractive-answer';
import { HashingEmbedder, cosine, fnv1a, isZero } from './hashing-embedder';
import { Chunk, TextChunker } from './text-chunker';
import { fold, terms } from './text-normalizer';

/**
 * Le circuit du backend (DocumentService + RagService, mode local) rejoué dans le navigateur,
 * avec un stockage en mémoire. Sert la démonstration en ligne, sans serveur ni clé d'API.
 */

const TOP_K = 4;
const MAX_TOP_K = 10;
const CANDIDATE_FACTOR = 3;
const TITLE_BONUS = 0.05;
const MIN_SCORE = 0.12;
const MAX_TITLE_LENGTH = 120;

interface StoredPassage {
  chunk: Chunk;
  embedding: Float32Array;
}

interface StoredDocument {
  summary: DocumentSummary;
  hash: string;
  passages: StoredPassage[];
}

interface Scored {
  document: DocumentSummary;
  passage: Chunk;
  score: number;
}

export class DemoError extends Error {
  constructor(
    message: string,
    readonly status: number,
  ) {
    super(message);
  }
}

export class DemoEngine {
  private readonly documents = new Map<string, StoredDocument>();
  private readonly embedder = new HashingEmbedder(384);
  private readonly chunker = new TextChunker(800, 150);
  private sequence = 0;

  constructor(private readonly clock: () => Date = () => new Date()) {}

  ingestText(fileName: string, text: string, type: DocumentType | null, sizeBytes = text.length): DocumentSummary {
    const cleaned = clean(text);
    if (!cleaned.trim()) {
      throw new DemoError('Le fichier ne contient aucun texte', 422);
    }
    const hash = `${fnv1a(cleaned) >>> 0}-${cleaned.length}`;
    if ([...this.documents.values()].some((d) => d.hash === hash)) {
      throw new DemoError(`Le fichier « ${fileName} » a déjà été déposé (contenu identique)`, 409);
    }
    const title = defaultTitle(fileName, cleaned);
    const chunks = this.chunker.chunk([{ number: null, text: cleaned }]);
    const passages = chunks.map((chunk) => ({
      chunk,
      embedding: this.embedder.embed(`${title}\n${chunk.text}`),
    }));
    this.sequence += 1;
    const summary: DocumentSummary = {
      id: `demo-${this.sequence}`,
      title,
      type: type ?? guessType(fileName, cleaned),
      fileName,
      mediaType: 'text/plain',
      sizeBytes,
      pageCount: 1,
      passageCount: passages.length,
      createdAt: new Date(this.clock().getTime() + this.sequence).toISOString(),
    };
    this.documents.set(summary.id, { summary, hash, passages });
    return summary;
  }

  list(): DocumentSummary[] {
    return [...this.documents.values()]
      .map((d) => d.summary)
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt) || a.title.localeCompare(b.title));
  }

  delete(id: string): void {
    if (!this.documents.delete(id)) {
      throw new DemoError(`Aucun document avec l'identifiant ${id}`, 404);
    }
  }

  passage(documentId: string, position: number): PassageResponse {
    const document = this.documents.get(documentId);
    const passage = document?.passages.find((p) => p.chunk.position === position);
    if (!document || !passage) {
      throw new DemoError('Passage introuvable', 404);
    }
    return {
      documentId,
      documentTitle: document.summary.title,
      position,
      page: passage.chunk.page ?? undefined,
      content: passage.chunk.text,
    };
  }

  ask(request: QuestionRequest): AnswerResponse {
    const start = performance.now();
    const generator = 'extractif-local';
    const question = request.question.trim();
    const done = (status: AnswerResponse['status'], answer: string, sources: Source[]): AnswerResponse => ({
      status,
      answer,
      sources,
      generator,
      durationMs: Math.round(performance.now() - start),
    });

    const query = this.embedder.embed(question);
    if (isZero(query)) {
      return done('NOT_FOUND', 'La question ne contient aucun terme exploitable.', []);
    }
    const topK = request.topK ? Math.min(Math.max(request.topK, 1), MAX_TOP_K) : TOP_K;
    const questionTerms = new Set(terms(question));
    const passages = this.search(query, topK * CANDIDATE_FACTOR, request.documentType ?? null)
      .filter((p) => p.score >= MIN_SCORE)
      .map((p) => ({ p, ranking: p.score + TITLE_BONUS * titleMatches(p.document.title, questionTerms) }))
      .sort((a, b) => b.ranking - a.ranking)
      .slice(0, topK)
      .map(({ p }) => p);
    if (passages.length === 0) {
      return done('NOT_FOUND', 'Aucun passage des documents ne correspond à la question.', []);
    }
    const generation = extractiveAnswer(
      question,
      passages.map((p) => ({ documentTitle: p.document.title, content: p.passage.text })),
    );
    if (generation.kind === 'no-answer') {
      return done('NOT_FOUND', 'Les passages consultés ne contiennent pas la réponse.', toSources(passages, []));
    }
    const parsed = parseCitations(generation.content, passages.length);
    return done('ANSWERED', parsed.text, toSources(passages, parsed.cited));
  }

  private search(query: Float32Array, limit: number, type: DocumentType | null): Scored[] {
    const results: Scored[] = [];
    for (const document of this.documents.values()) {
      if (type && document.summary.type !== type) {
        continue;
      }
      for (const passage of document.passages) {
        results.push({ document: document.summary, passage: passage.chunk, score: cosine(query, passage.embedding) });
      }
    }
    return results
      .sort((a, b) => b.score - a.score || a.passage.position - b.passage.position)
      .slice(0, limit);
  }
}

function toSources(passages: Scored[], cited: number[]): Source[] {
  return passages.map((p, i) => ({
    number: i + 1,
    documentId: p.document.id,
    documentTitle: p.document.title,
    documentType: p.document.type,
    position: p.passage.position,
    page: p.passage.page ?? undefined,
    excerpt: p.passage.text,
    score: Math.round(p.score * 1000) / 1000,
    cited: cited.includes(i + 1),
  }));
}

function titleMatches(title: string, questionTerms: Set<string>): number {
  return [...new Set(terms(title))].filter((t) => questionTerms.has(t)).length;
}

const NO_BREAK_SPACE = String.fromCharCode(0x00a0);
const NARROW_NO_BREAK_SPACE = String.fromCharCode(0x202f);
const BYTE_ORDER_MARK = 0xfeff;

function clean(text: string): string {
  const withoutBom = text.charCodeAt(0) === BYTE_ORDER_MARK ? text.slice(1) : text;
  return withoutBom
    .replaceAll('\r\n', '\n')
    .replaceAll('\r', '\n')
    .replaceAll(NO_BREAK_SPACE, ' ')
    .replaceAll(NARROW_NO_BREAK_SPACE, ' ');
}

/** Même règle que DocumentService.defaultTitle : première ligne si elle a l'allure d'un titre. */
export function defaultTitle(fileName: string, text: string): string {
  const firstLine =
    text
      .split('\n')
      .map((l) => l.trim())
      .find((l) => l.length > 0) ?? '';
  if (firstLine.length >= 3 && firstLine.length <= MAX_TITLE_LENGTH) {
    return firstLine;
  }
  const dot = fileName.lastIndexOf('.');
  const base = dot > 0 ? fileName.slice(0, dot) : fileName;
  return base.trim() ? base.slice(0, MAX_TITLE_LENGTH) : 'Document sans titre';
}

/** Même règle que DocumentType.guess côté Java. */
export function guessType(fileName: string, text: string): DocumentType {
  const fromName = fromKeywords(fold(fileName));
  return fromName !== 'OTHER' ? fromName : fromKeywords(fold(text.slice(0, 400)));
}

function fromKeywords(folded: string): DocumentType {
  if (folded.includes('facture') || folded.includes('invoice')) {
    return 'INVOICE';
  }
  if (folded.includes('contrat') || folded.includes('avenant') || folded.includes('conditions generales')) {
    return 'CONTRACT';
  }
  return 'OTHER';
}
