import { Injectable } from '@angular/core';
import { Observable, defer, delay, from, map, of, throwError } from 'rxjs';
import { ApiClient, ApiError } from '../core/api-client';
import { AnswerResponse, DocumentSummary, DocumentType, PassageResponse, QuestionRequest } from '../core/models';
import { DemoEngine, DemoError } from './demo-engine';
import { SAMPLE_DOCUMENTS } from './sample-documents.generated';

const TEXT_EXTENSIONS = ['txt', 'md', 'text'];
const MAX_SIZE = 10 * 1024 * 1024;

/**
 * Le backend rejoué dans le navigateur, sur les documents de la PME fictive. Un court délai
 * simule le réseau pour que l'interface montre ses états de chargement comme en vrai.
 */
@Injectable()
export class DemoApiClient extends ApiClient {
  private readonly engine = new DemoEngine();

  constructor() {
    super();
    for (const sample of SAMPLE_DOCUMENTS) {
      this.engine.ingestText(sample.fileName, sample.text, null);
    }
  }

  listDocuments(): Observable<DocumentSummary[]> {
    return this.run(() => this.engine.list());
  }

  upload(file: File, type: DocumentType | null): Observable<DocumentSummary> {
    const extension = file.name.includes('.') ? file.name.split('.').pop()!.toLowerCase() : '';
    if (!TEXT_EXTENSIONS.includes(extension) && !file.type.startsWith('text/')) {
      const message =
        extension === 'pdf'
          ? 'La démonstration en ligne lit les fichiers texte (.txt, .md). Les PDF sont lus par le backend Java (PDFBox) : lancez le projet avec Docker Compose pour les déposer.'
          : 'Format non pris en charge : déposez un fichier texte (.txt, .md).';
      return throwError(() => new ApiError(message, 415));
    }
    if (file.size > MAX_SIZE) {
      return throwError(() => new ApiError('Le fichier dépasse 10 Mo.', 413));
    }
    return from(file.text()).pipe(
      delay(300),
      map((text) => this.call(() => this.engine.ingestText(file.name, text, type, file.size))),
    );
  }

  deleteDocument(id: string): Observable<void> {
    return this.run(() => this.engine.delete(id));
  }

  passage(documentId: string, position: number): Observable<PassageResponse> {
    return this.run(() => this.engine.passage(documentId, position));
  }

  ask(request: QuestionRequest): Observable<AnswerResponse> {
    return this.run(() => this.engine.ask(request), 350);
  }

  private run<T>(action: () => T, latency = 150): Observable<T> {
    return defer(() => of(null).pipe(delay(latency), map(() => this.call(action))));
  }

  private call<T>(action: () => T): T {
    try {
      return action();
    } catch (error) {
      if (error instanceof DemoError) {
        throw new ApiError(error.message, error.status);
      }
      throw error;
    }
  }
}
