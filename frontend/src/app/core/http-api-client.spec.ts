import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { ApiError } from './api-client';
import { HttpApiClient } from './http-api-client';
import { AnswerResponse } from './models';

describe('HttpApiClient', () => {
  let client: HttpApiClient;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [HttpApiClient, provideHttpClient(), provideHttpClientTesting()],
    });
    client = TestBed.inject(HttpApiClient);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('pose la question en JSON sur /api/questions', async () => {
    const response: AnswerResponse = {
      status: 'ANSWERED',
      answer: 'Préavis de 3 mois [1]',
      sources: [],
      generator: 'extractif-local',
      durationMs: 4,
    };
    const pending = firstValueFrom(client.ask({ question: 'Quel préavis ?', documentType: 'CONTRACT' }));

    const request = http.expectOne('/api/questions');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ question: 'Quel préavis ?', documentType: 'CONTRACT' });
    request.flush(response);

    expect(await pending).toEqual(response);
  });

  it('envoie le fichier et le type en multipart', async () => {
    const file = new File(['Total TTC : 5 160,00 €'], 'facture.txt', { type: 'text/plain' });
    const pending = firstValueFrom(client.upload(file, 'INVOICE'));

    const request = http.expectOne('/api/documents');
    const body = request.request.body as FormData;
    expect(request.request.method).toBe('POST');
    expect((body.get('file') as File).name).toBe('facture.txt');
    expect(body.get('type')).toBe('INVOICE');
    request.flush({ id: '1', title: 'Facture', passageCount: 1 });

    expect((await pending).title).toBe('Facture');
  });

  it('transforme une erreur problem+json en message lisible', async () => {
    const pending = firstValueFrom(client.deleteDocument('inconnu'));

    http
      .expectOne('/api/documents/inconnu')
      .flush(
        { title: 'Document introuvable', detail: 'Aucun document avec l’identifiant inconnu', code: 'document_introuvable' },
        { status: 404, statusText: 'Not Found' },
      );

    await expect(pending).rejects.toEqual(new ApiError('Aucun document avec l’identifiant inconnu', 404));
  });
});
