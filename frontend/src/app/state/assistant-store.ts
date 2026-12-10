import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ApiClient, ApiError } from '../core/api-client';
import { AnswerResponse, DocumentSummary, DocumentType } from '../core/models';

/** État de l'écran, en signaux : documents, question en cours, réponse, source sélectionnée. */
@Injectable({ providedIn: 'root' })
export class AssistantStore {
  private readonly api = inject(ApiClient);

  readonly documents = signal<DocumentSummary[]>([]);
  readonly loadingDocuments = signal(false);
  readonly uploading = signal(false);
  readonly asking = signal(false);
  readonly question = signal('');
  readonly answer = signal<AnswerResponse | null>(null);
  readonly selectedSource = signal<number | null>(null);
  readonly error = signal<string | null>(null);
  readonly notice = signal<string | null>(null);

  readonly hasDocuments = computed(() => this.documents().length > 0);
  readonly selected = computed(() => {
    const number = this.selectedSource();
    return this.answer()?.sources.find((s) => s.number === number) ?? null;
  });

  async loadDocuments(): Promise<void> {
    this.loadingDocuments.set(true);
    try {
      this.documents.set(await firstValueFrom(this.api.listDocuments()));
    } catch (error) {
      this.fail(error);
    } finally {
      this.loadingDocuments.set(false);
    }
  }

  async upload(file: File, type: DocumentType | null): Promise<void> {
    this.uploading.set(true);
    this.error.set(null);
    this.notice.set(null);
    try {
      const document = await firstValueFrom(this.api.upload(file, type));
      this.notice.set(`« ${document.title} » est indexé (${document.passageCount} passage${document.passageCount > 1 ? 's' : ''}).`);
      await this.loadDocuments();
    } catch (error) {
      this.fail(error);
    } finally {
      this.uploading.set(false);
    }
  }

  async remove(document: DocumentSummary): Promise<void> {
    this.error.set(null);
    try {
      await firstValueFrom(this.api.deleteDocument(document.id), { defaultValue: undefined });
      this.notice.set(`« ${document.title} » est supprimé.`);
      if (this.answer()?.sources.some((s) => s.documentId === document.id)) {
        this.answer.set(null);
        this.selectedSource.set(null);
      }
      await this.loadDocuments();
    } catch (error) {
      this.fail(error);
    }
  }

  async ask(question: string, documentType: DocumentType | null): Promise<void> {
    const text = question.trim();
    if (!text || this.asking()) {
      return;
    }
    this.question.set(text);
    this.asking.set(true);
    this.error.set(null);
    this.selectedSource.set(null);
    try {
      const answer = await firstValueFrom(
        this.api.ask({ question: text, ...(documentType ? { documentType } : {}) }),
      );
      this.answer.set(answer);
      const firstCited = answer.sources.find((s) => s.cited);
      this.selectedSource.set(firstCited?.number ?? null);
    } catch (error) {
      this.answer.set(null);
      this.fail(error);
    } finally {
      this.asking.set(false);
    }
  }

  selectSource(number: number): void {
    this.selectedSource.set(this.selectedSource() === number ? null : number);
  }

  dismissMessages(): void {
    this.error.set(null);
    this.notice.set(null);
  }

  private fail(error: unknown): void {
    this.error.set(
      error instanceof ApiError || error instanceof Error ? error.message : 'Une erreur inattendue est survenue.',
    );
  }
}
