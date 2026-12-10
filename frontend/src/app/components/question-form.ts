import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core';
import { DOCUMENT_TYPE_LABELS, DocumentType } from '../core/models';

export interface QuestionSubmit {
  question: string;
  documentType: DocumentType | null;
}

@Component({
  selector: 'app-question-form',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <form class="question-form" (submit)="submit($event)">
      <label class="field-label" for="question">Votre question</label>
      <div class="question-row">
        <textarea
          id="question"
          name="question"
          rows="2"
          maxlength="500"
          placeholder="Ex. : Quel est le préavis pour résilier le contrat de maintenance ?"
          [value]="text()"
          (input)="text.set($any($event.target).value)"
          (keydown.enter)="submitOnEnter($any($event))"
        ></textarea>
        <button class="btn btn-primary" type="submit" [disabled]="!canSubmit()">
          @if (busy()) {
            <span class="spinner" aria-hidden="true"></span> Recherche…
          } @else {
            Demander
          }
        </button>
      </div>
      <div class="question-options">
        <label for="type">Chercher dans</label>
        <select id="type" name="type" [value]="type()" (change)="type.set($any($event.target).value)">
          <option value="">tous les documents</option>
          @for (option of types; track option.value) {
            <option [value]="option.value">{{ option.label }}</option>
          }
        </select>
      </div>
      <div class="suggestions" aria-label="Questions d'exemple">
        @for (suggestion of suggestions(); track suggestion) {
          <button type="button" class="chip" [disabled]="busy()" (click)="ask(suggestion)">
            {{ suggestion }}
          </button>
        }
      </div>
    </form>
  `,
})
export class QuestionForm {
  readonly busy = input(false);
  readonly suggestions = input<readonly string[]>([]);
  readonly submitted = output<QuestionSubmit>();

  protected readonly text = signal('');
  protected readonly type = signal<DocumentType | ''>('');
  protected readonly types = (Object.keys(DOCUMENT_TYPE_LABELS) as DocumentType[]).map((value) => ({
    value,
    label: `les ${DOCUMENT_TYPE_LABELS[value].toLowerCase()}s`,
  }));

  protected canSubmit(): boolean {
    return !this.busy() && this.text().trim().length > 0;
  }

  protected submit(event: Event): void {
    event.preventDefault();
    if (this.canSubmit()) {
      this.submitted.emit({ question: this.text().trim(), documentType: this.type() || null });
    }
  }

  protected submitOnEnter(event: KeyboardEvent): void {
    if (!event.shiftKey) {
      this.submit(event);
    }
  }

  protected ask(suggestion: string): void {
    this.text.set(suggestion);
    this.submitted.emit({ question: suggestion, documentType: this.type() || null });
  }
}
