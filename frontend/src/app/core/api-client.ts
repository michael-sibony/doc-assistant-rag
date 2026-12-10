import { Observable } from 'rxjs';
import { AnswerResponse, DocumentSummary, DocumentType, PassageResponse, QuestionRequest } from './models';

/**
 * Accès aux données. Deux implémentations : {@link HttpApiClient} parle au backend Java,
 * {@link DemoApiClient} rejoue le même traitement dans le navigateur pour la démonstration en ligne.
 */
export abstract class ApiClient {
  abstract listDocuments(): Observable<DocumentSummary[]>;

  abstract upload(file: File, type: DocumentType | null): Observable<DocumentSummary>;

  abstract deleteDocument(id: string): Observable<void>;

  abstract passage(documentId: string, position: number): Observable<PassageResponse>;

  abstract ask(request: QuestionRequest): Observable<AnswerResponse>;
}

/** Erreur lisible par l'utilisateur, quelle que soit l'implémentation. */
export class ApiError extends Error {
  constructor(
    message: string,
    readonly status: number,
  ) {
    super(message);
  }
}
