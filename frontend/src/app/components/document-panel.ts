import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core';
import { DOCUMENT_TYPE_LABELS, DocumentSummary, DocumentType } from '../core/models';

export interface UploadRequest {
  file: File;
  type: DocumentType | null;
}

@Component({
  selector: 'app-document-panel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div
      class="dropzone"
      [class.dropzone-active]="dragging()"
      (dragover)="onDragOver($event)"
      (dragleave)="dragging.set(false)"
      (drop)="onDrop($event)"
    >
      <p class="dropzone-title">Déposer un document</p>
      <p class="dropzone-hint">
        @if (demo()) {
          Fichier texte (.txt, .md) lu dans le navigateur. Les PDF passent par le backend Java.
        } @else {
          PDF ou fichier texte (.txt, .md), 10 Mo au plus.
        }
      </p>
      <div class="dropzone-actions">
        <select aria-label="Type du document" [value]="type()" (change)="type.set($any($event.target).value)">
          <option value="">Type deviné</option>
          @for (option of types; track option.value) {
            <option [value]="option.value">{{ option.label }}</option>
          }
        </select>
        <label class="btn btn-secondary" [class.btn-disabled]="uploading()">
          @if (uploading()) {
            <span class="spinner" aria-hidden="true"></span> Indexation…
          } @else {
            Choisir un fichier
          }
          <input
            class="visually-hidden"
            type="file"
            [accept]="demo() ? '.txt,.md,text/plain' : '.pdf,.txt,.md,application/pdf,text/plain'"
            [disabled]="uploading()"
            (change)="onFileSelected($event)"
          />
        </label>
      </div>
    </div>

    <h3 class="section-title">
      Documents indexés <span class="count">{{ documents().length }}</span>
    </h3>
    @if (loading() && documents().length === 0) {
      <p class="muted">Chargement…</p>
    } @else if (documents().length === 0) {
      <p class="muted">Aucun document. Déposez une facture ou un contrat pour commencer.</p>
    } @else {
      <ul class="document-list">
        @for (document of documents(); track document.id) {
          <li class="document">
            <div class="document-main">
              <span class="badge badge-{{ document.type.toLowerCase() }}">{{ label(document.type) }}</span>
              <span class="document-title" [title]="document.fileName">{{ document.title }}</span>
            </div>
            <div class="document-side">
              <span class="muted">{{ document.passageCount }} passage{{ document.passageCount > 1 ? 's' : '' }}</span>
              <button
                type="button"
                class="icon-button"
                [attr.aria-label]="'Supprimer ' + document.title"
                title="Supprimer"
                (click)="removed.emit(document)"
              >
                ✕
              </button>
            </div>
          </li>
        }
      </ul>
    }
  `,
})
export class DocumentPanel {
  readonly documents = input<DocumentSummary[]>([]);
  readonly loading = input(false);
  readonly uploading = input(false);
  readonly demo = input(false);
  readonly uploaded = output<UploadRequest>();
  readonly removed = output<DocumentSummary>();

  protected readonly dragging = signal(false);
  protected readonly type = signal<DocumentType | ''>('');
  protected readonly types = (Object.keys(DOCUMENT_TYPE_LABELS) as DocumentType[]).map((value) => ({
    value,
    label: DOCUMENT_TYPE_LABELS[value],
  }));

  protected label(type: DocumentType): string {
    return DOCUMENT_TYPE_LABELS[type];
  }

  protected onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.dragging.set(true);
  }

  protected onDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragging.set(false);
    const file = event.dataTransfer?.files.item(0);
    if (file && !this.uploading()) {
      this.uploaded.emit({ file, type: this.type() || null });
    }
  }

  protected onFileSelected(event: Event): void {
    const field = event.target as HTMLInputElement;
    const file = field.files?.item(0);
    if (file) {
      this.uploaded.emit({ file, type: this.type() || null });
    }
    field.value = '';
  }
}
