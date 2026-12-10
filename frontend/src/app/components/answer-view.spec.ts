import { TestBed } from '@angular/core/testing';
import { AnswerResponse } from '../core/models';
import { AnswerView } from './answer-view';

const ANSWER: AnswerResponse = {
  status: 'ANSWERED',
  answer: 'Chaque partie peut résilier le contrat avec un préavis de 3 mois. [2]',
  sources: [
    { number: 1, documentId: 'a', documentTitle: 'Avenant n° 1', documentType: 'CONTRACT', position: 0, excerpt: 'Nouveau prix.', score: 0.477, cited: false },
    { number: 2, documentId: 'b', documentTitle: 'Contrat de maintenance', documentType: 'CONTRACT', position: 2, page: 3, excerpt: 'Chaque partie peut résilier le contrat avec un préavis de 3 mois.', score: 0.44, cited: true },
  ],
  generator: 'extractif-local',
  durationMs: 2,
};

async function render(answer: AnswerResponse, selected: number | null) {
  const fixture = TestBed.createComponent(AnswerView);
  fixture.componentRef.setInput('answer', answer);
  fixture.componentRef.setInput('question', 'Quel est le préavis pour résilier ?');
  fixture.componentRef.setInput('selected', selected);
  await fixture.whenStable();
  return fixture;
}

describe('AnswerView', () => {
  it('rend chaque renvoi [n] comme un bouton qui ouvre sa source', async () => {
    const fixture = await render(ANSWER, null);
    const emitted: number[] = [];
    fixture.componentInstance.sourceSelected.subscribe((n) => emitted.push(n));
    const element = fixture.nativeElement as HTMLElement;

    const citation = element.querySelector<HTMLButtonElement>('.answer-text .citation')!;
    expect(citation.textContent?.trim()).toBe('2');
    expect(citation.getAttribute('aria-label')).toBe('Voir la source 2');
    citation.click();

    expect(emitted).toEqual([2]);
    expect(element.querySelectorAll('.source')).toHaveLength(2);
    expect(element.querySelector('.source-cited .source-title')?.textContent).toContain('Contrat de maintenance');
  });

  it('déplie la source sélectionnée et surligne les termes de la question', async () => {
    const fixture = await render(ANSWER, 2);
    const element = fixture.nativeElement as HTMLElement;

    const marks = [...element.querySelectorAll('.source-excerpt mark')].map((m) => m.textContent);
    expect(marks).toEqual(['résilier', 'préavis']);
    expect(element.querySelector('.source-open .source-meta')?.textContent).toContain('passage 3, page 3, similarité 0,44');
  });

  it('annonce clairement l’absence de réponse au lieu d’en inventer une', async () => {
    const fixture = await render(
      { ...ANSWER, status: 'NOT_FOUND', answer: 'Aucun passage des documents ne correspond à la question.', sources: [] },
      null,
    );
    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('.answer-not-found')?.textContent).toContain('Pas de réponse dans les documents.');
    expect(element.querySelector('.sources')).toBeNull();
  });
});
