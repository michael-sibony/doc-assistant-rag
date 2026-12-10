import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, throwError } from 'rxjs';
import { ApiClient, ApiError } from './api-client';
import { AnswerResponse, DocumentSummary, DocumentType, PassageResponse, QuestionRequest } from './models';

/** Client du backend Java. Les erreurs problem+json (RFC 9457) deviennent des messages lisibles. */
@Injectable()
export class HttpApiClient extends ApiClient {
  private readonly http = inject(HttpClient);
  private readonly base = '/api';

  listDocuments(): Observable<DocumentSummary[]> {
    return this.http.get<DocumentSummary[]>(`${this.base}/documents`).pipe(catchError(toApiError));
  }

  upload(file: File, type: DocumentType | null): Observable<DocumentSummary> {
    const form = new FormData();
    form.append('file', file, file.name);
    if (type) {
      form.append('type', type);
    }
    return this.http
      .post<DocumentSummary>(`${this.base}/documents`, form)
      .pipe(catchError(toApiError));
  }

  deleteDocument(id: string): Observable<void> {
    return this.http
      .delete<void>(`${this.base}/documents/${encodeURIComponent(id)}`)
      .pipe(catchError(toApiError));
  }

  passage(documentId: string, position: number): Observable<PassageResponse> {
    return this.http
      .get<PassageResponse>(
        `${this.base}/documents/${encodeURIComponent(documentId)}/passages/${position}`,
      )
      .pipe(catchError(toApiError));
  }

  ask(request: QuestionRequest): Observable<AnswerResponse> {
    return this.http
      .post<AnswerResponse>(`${this.base}/questions`, request)
      .pipe(catchError(toApiError));
  }
}

function toApiError(error: HttpErrorResponse): Observable<never> {
  const problem = error.error as { detail?: string } | null;
  const message =
    error.status === 0
      ? 'Le serveur ne répond pas. Vérifiez que le backend est démarré.'
      : (problem?.detail ?? `Erreur ${error.status}`);
  return throwError(() => new ApiError(message, error.status));
}
