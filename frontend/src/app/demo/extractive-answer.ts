import { splitSentences } from './sentences';
import { fold, terms } from './text-normalizer';

/** Réécriture fidèle de ExtractiveAnswerGenerator.java (voir sa documentation pour le barème). */

export interface RetrievedPassage {
  documentTitle: string;
  content: string;
}

export type Generation = { kind: 'text'; content: string } | { kind: 'no-answer' };

export const MAX_SENTENCES = 3;
const KEEP_RATIO = 0.9;

const AMOUNT_QUESTION =
  /\b(montant|montants|combien|prix|cout|couts|tarif|total|payer|reste|taux|penalite|penalites|indemnite|remise|escompte|acompte|tva|ht|ttc)\b/;
const TIME_QUESTION = /\b(quand|date|dates|echeance|delai|delais|duree|preavis|jusqu|temps)\b/;
const AMOUNT = /\d[\d .]*(,\d+)?\s*(€|eur\b|euros?\b)|\d+(,\d+)?\s*%/;
const DATE_OR_DURATION =
  /\b\d{1,2}(er)?\s+(janvier|fevrier|mars|avril|mai|juin|juillet|aout|septembre|octobre|novembre|decembre)\b|\b\d+\s+(jours?|mois|ans?|annees?|heures?|semaines?)\b/;
const LIST_MARKER = /^[-*•]\s+/;

interface Candidate {
  sentence: string;
  citation: number;
  score: number;
  rank: number;
  index: number;
}

export function extractiveAnswer(question: string, passages: RetrievedPassage[]): Generation {
  const foldedQuestion = fold(question);
  const wantsAmount = AMOUNT_QUESTION.test(foldedQuestion);
  const wantsTime = TIME_QUESTION.test(foldedQuestion);
  const questionTerms = new Set(terms(question));

  const candidates: Candidate[] = [];
  const seen = new Set<string>();
  passages.forEach((passage, rank) => {
    const titleTerms = terms(passage.documentTitle);
    const focus = focusTerms(questionTerms, titleTerms);
    const titleMatch = [...questionTerms].filter((t) => titleTerms.includes(t)).length;
    const foldedTitle = fold(passage.documentTitle);
    splitSentences(passage.content).forEach((sentence, index) => {
      const folded = fold(sentence);
      if (folded === foldedTitle || seen.has(folded)) {
        return;
      }
      seen.add(folded);
      const sentenceTerms = new Set(terms(sentence));
      const overlap = [...focus].filter((t) => sentenceTerms.has(t)).length;
      const answersIntent =
        (wantsAmount && AMOUNT.test(folded)) || (wantsTime && DATE_OR_DURATION.test(folded));
      if (overlap === 0 && !(answersIntent && rank === 0)) {
        return;
      }
      const score =
        overlap * 2 +
        (answersIntent ? 2 : 0) +
        (wantsAmount && sentenceTerms.has('total') ? 1 : 0) +
        titleMatch;
      candidates.push({ sentence, citation: rank + 1, score, rank, index });
    });
  });
  if (candidates.length === 0) {
    return { kind: 'no-answer' };
  }
  candidates.sort((a, b) => b.score - a.score || a.rank - b.rank || a.index - b.index);
  const best = candidates[0].score;
  const lines = candidates
    .filter((c) => c.score >= best * KEEP_RATIO)
    .slice(0, MAX_SENTENCES)
    .map((c) => `${c.sentence.replace(LIST_MARKER, '')} [${c.citation}]`);
  return { kind: 'text', content: lines.join('\n') };
}

function focusTerms(questionTerms: Set<string>, titleTerms: string[]): Set<string> {
  const focus = new Set([...questionTerms].filter((t) => !titleTerms.includes(t)));
  return focus.size === 0 ? questionTerms : focus;
}
