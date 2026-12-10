import { ChangeDetectionStrategy, Component, OnInit, inject } from '@angular/core';
import { DEMO_MODE } from './app.mode';
import { AnswerView } from './components/answer-view';
import { DocumentPanel, UploadRequest } from './components/document-panel';
import { QuestionForm, QuestionSubmit } from './components/question-form';
import { CONTACT_URL, REPOSITORY_URL } from './links';
import { AssistantStore } from './state/assistant-store';

export const SUGGESTIONS: readonly string[] = [
  'Quel est le montant TTC de la facture F-2026-0142 ?',
  'Quel est le préavis pour résilier le contrat de maintenance ?',
  'Quel est le nouveau prix annuel de la maintenance ?',
  'Quelles pénalités en cas de retard de paiement ?',
  'La facture F-2026-0157 est-elle réglée ?',
];

@Component({
  selector: 'app-root',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AnswerView, DocumentPanel, QuestionForm],
  templateUrl: './app.html',
})
export class App implements OnInit {
  protected readonly store = inject(AssistantStore);
  protected readonly demo = DEMO_MODE;
  protected readonly repositoryUrl = REPOSITORY_URL;
  protected readonly contactUrl = CONTACT_URL;
  protected readonly suggestions = SUGGESTIONS;

  ngOnInit(): void {
    void this.store.loadDocuments();
  }

  protected ask(request: QuestionSubmit): void {
    void this.store.ask(request.question, request.documentType);
  }

  protected upload(request: UploadRequest): void {
    void this.store.upload(request.file, request.type);
  }
}
