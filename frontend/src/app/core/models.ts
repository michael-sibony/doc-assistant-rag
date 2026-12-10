/** Contrat de l'API REST du backend Java (voir /swagger-ui.html). */

export type DocumentType = 'INVOICE' | 'CONTRACT' | 'OTHER';

export const DOCUMENT_TYPE_LABELS: Record<DocumentType, string> = {
  INVOICE: 'Facture',
  CONTRACT: 'Contrat',
  OTHER: 'Autre',
};

export interface DocumentSummary {
  id: string;
  title: string;
  type: DocumentType;
  fileName: string;
  mediaType: string;
  sizeBytes: number;
  pageCount: number;
  passageCount: number;
  createdAt: string;
}

export interface QuestionRequest {
  question: string;
  documentType?: DocumentType;
  topK?: number;
}

export interface Source {
  number: number;
  documentId: string;
  documentTitle: string;
  documentType: DocumentType;
  position: number;
  page?: number;
  excerpt: string;
  score: number;
  cited: boolean;
}

export type AnswerStatus = 'ANSWERED' | 'NOT_FOUND';

export interface AnswerResponse {
  status: AnswerStatus;
  answer: string;
  sources: Source[];
  generator: string;
  durationMs: number;
}

export interface PassageResponse {
  documentId: string;
  documentTitle: string;
  position: number;
  page?: number;
  content: string;
}
