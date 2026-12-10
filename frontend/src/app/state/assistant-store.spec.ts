import { TestBed } from '@angular/core/testing';
import { Observable, of, throwError } from 'rxjs';
import { ApiClient, ApiError } from '../core/api-client';
import { AnswerResponse, DocumentSummary } from '../core/models';
import { AssistantStore } from './assistant-store';

const INVOICE: DocumentSummary = {
  id: 'doc-1',
  title: 'Facture F-2026-0142',
  type: 'INVOICE',
  fileName: 'facture.txt',
  mediaType: 'text/plain',
  sizeBytes: 120,
  pageCount: 1,
  passageCount: 2,
  createdAt: '2026-12-01T10:00:00Z',
};

const ANSWER: AnswerResponse = {
  status: 'ANSWERED',
  answer: 'Total TTC : 5 160,00 € [2]',
  sources: [
    { number: 1, documentId: 'doc-1', documentTitle: 'Facture', documentType: 'INVOICE', position: 0, excerpt: 'a', score: 0.4, cited: false },
    { number: 2, documentId: 'doc-1', documentTitle: 'Facture', documentType: 'INVOICE', position: 1, excerpt: 'b', score: 0.3, cited: true },
  ],
  generator: 'extractif-local',
  durationMs: 3,
};

class FakeApi extends ApiClient {
  documents: DocumentSummary[] = [INVOICE];
  askResult: Observable<AnswerResponse> = of(ANSWER);
  lastQuestion: unknown;

  listDocuments = () => of(this.documents);
  upload = () => {
    this.documents = [...this.documents, { ...INVOICE, id: 'doc-2', title: 'Contrat' }];
    return of({ ...INVOICE, id: 'doc-2', title: 'Contrat', passageCount: 1 });
  };
  deleteDocument = (id: string) => {
    this.documents = this.documents.filter((d) => d.id !== id);
    return of(undefined);
  };
  passage = () => throwError(() => new Error('inutile ici'));
  ask = (request: unknown) => {
    this.lastQuestion = request;
    return this.askResult;
  };
}

describe('AssistantStore', () => {
  let api: FakeApi;
  let store: AssistantStore;

  beforeEach(() => {
    api = new FakeApi();
    TestBed.configureTestingModule({ providers: [{ provide: ApiClient, useValue: api }] });
    store = TestBed.inject(AssistantStore);
  });

  it('pose la question, garde la réponse et ouvre la première source citée', async () => {
    await store.ask('  Quel est le montant TTC ?  ', 'INVOICE');

    expect(api.lastQuestion).toEqual({ question: 'Quel est le montant TTC ?', documentType: 'INVOICE' });
    expect(store.answer()).toEqual(ANSWER);
    expect(store.selectedSource()).toBe(2);
    expect(store.selected()?.excerpt).toBe('b');
    expect(store.asking()).toBe(false);
  });

  it('ignore une question vide', async () => {
    await store.ask('   ', null);

    expect(api.lastQuestion).toBeUndefined();
  });

  it('affiche le message de l’API en cas d’échec', async () => {
    api.askResult = throwError(() => new ApiError('Le fournisseur de modèle de langage ne répond pas.', 503));

    await store.ask('Quel préavis ?', null);

    expect(store.error()).toBe('Le fournisseur de modèle de langage ne répond pas.');
    expect(store.answer()).toBeNull();
    expect(store.asking()).toBe(false);
  });

  it('recharge la liste après un dépôt et une suppression', async () => {
    await store.loadDocuments();
    expect(store.documents()).toHaveLength(1);

    await store.upload(new File(['x'], 'contrat.txt'), null);
    expect(store.documents()).toHaveLength(2);
    expect(store.notice()).toContain('« Contrat » est indexé (1 passage)');

    await store.ask('Quel montant ?', null);
    await store.remove(INVOICE);
    expect(store.documents().map((d) => d.id)).toEqual(['doc-2']);
    expect(store.answer()).toBeNull();
  });

  it('referme une source déjà ouverte', () => {
    store.selectSource(1);
    store.selectSource(1);

    expect(store.selectedSource()).toBeNull();
  });
});
