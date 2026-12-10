import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { highlightTerms } from '../core/highlight';
import { AnswerResponse, DOCUMENT_TYPE_LABELS, Source } from '../core/models';
import { answerSegments } from '../demo/citation-parser';

@Component({
  selector: 'app-answer-view',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let result = answer();
    <section class="answer" [class.answer-missing]="result.status === 'NOT_FOUND'" aria-live="polite">
      <p class="answer-question">« {{ question() }} »</p>
      @if (result.status === 'ANSWERED') {
        <p class="answer-text">
          @for (segment of segments(); track $index) {
            @if (segment.kind === 'text') {
              <span>{{ segment.text }}</span>
            } @else {
              @for (n of segment.numbers; track n) {
                <button
                  type="button"
                  class="citation"
                  [class.citation-active]="selected() === n"
                  [attr.aria-label]="'Voir la source ' + n"
                  (click)="sourceSelected.emit(n)"
                >{{ n }}</button>
              }
            }
          }
        </p>
      } @else {
        <p class="answer-text answer-not-found">
          <strong>Pas de réponse dans les documents.</strong> {{ result.answer }}
          Rien n'est inventé : reformulez la question ou déposez le document qui contient l'information.
        </p>
      }
      <p class="answer-meta">
        {{ generatorLabel() }}, {{ result.durationMs }} ms, {{ result.sources.length }} passage{{ result.sources.length > 1 ? 's' : '' }} consulté{{ result.sources.length > 1 ? 's' : '' }}
      </p>
    </section>

    @if (result.sources.length > 0) {
      <section class="sources" aria-label="Sources">
        <h3 class="section-title">Sources</h3>
        <ol class="source-list">
          @for (source of result.sources; track source.number) {
            <li class="source" [class.source-cited]="source.cited" [class.source-open]="selected() === source.number">
              <button
                type="button"
                class="source-head"
                [attr.aria-expanded]="selected() === source.number"
                (click)="sourceSelected.emit(source.number)"
              >
                <span class="source-number">{{ source.number }}</span>
                <span class="source-title">{{ source.documentTitle }}</span>
                <span class="badge badge-{{ source.documentType.toLowerCase() }}">{{ typeLabel(source) }}</span>
              </button>
              <p class="source-meta">
                @if (source.cited) {
                  <span class="source-flag">citée</span>
                }
                {{ location(source) }}, similarité {{ similarity(source) }}
              </p>
              @if (selected() === source.number) {
                <!-- Sur une seule ligne : un espace entre deux morceaux décalerait la ponctuation. -->
                <blockquote class="source-excerpt">@for (part of highlight(source); track $index) {@if (part.hit) {<mark>{{ part.text }}</mark>} @else {<span>{{ part.text }}</span>}}</blockquote>
              }
            </li>
          }
        </ol>
      </section>
    }
  `,
})
export class AnswerView {
  readonly answer = input.required<AnswerResponse>();
  readonly question = input('');
  readonly selected = input<number | null>(null);
  readonly sourceSelected = output<number>();

  protected readonly segments = computed(() => answerSegments(this.answer().answer));
  protected readonly generatorLabel = computed(() => {
    const generator = this.answer().generator;
    return generator === 'extractif-local'
      ? 'Réponse extractive locale (phrases recopiées des documents, sans modèle de langage)'
      : `Réponse rédigée par ${generator}`;
  });

  protected similarity(source: Source): string {
    return source.score.toFixed(2).replace('.', ',');
  }

  protected location(source: Source): string {
    const passage = `passage ${source.position + 1}`;
    return source.page ? `${passage}, page ${source.page}` : passage;
  }

  protected typeLabel(source: Source): string {
    return DOCUMENT_TYPE_LABELS[source.documentType];
  }

  protected highlight(source: Source) {
    return highlightTerms(source.excerpt, this.question());
  }
}
