import { TestBed } from '@angular/core/testing';
import { App, SUGGESTIONS } from './app';
import { ApiClient } from './core/api-client';
import { DemoApiClient } from './demo/demo-api-client';
import { CONTACT_URL, REPOSITORY_URL } from './links';

/** L'application complète sur le client de démonstration : liste, question, réponse sourcée. */
describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [{ provide: ApiClient, useClass: DemoApiClient }],
    }).compileComponents();
  });

  it('met le dépôt GitHub et le contact au centre du premier écran', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const hero = (fixture.nativeElement as HTMLElement).querySelector('.hero')!;

    expect(hero.querySelector('h1')?.textContent).toContain('factures');
    const links = [...hero.querySelectorAll<HTMLAnchorElement>('.hero-actions a')].map((a) => a.href);
    expect(links).toEqual([REPOSITORY_URL, CONTACT_URL]);
  });

  it('charge les documents puis répond à une question d’exemple avec ses sources', async () => {
    const fixture = TestBed.createComponent(App);
    const element = fixture.nativeElement as HTMLElement;
    fixture.autoDetectChanges();

    await vi.waitFor(() => expect(element.querySelectorAll('.document')).toHaveLength(6), { timeout: 3000 });

    const suggestion = [...element.querySelectorAll<HTMLButtonElement>('.chip')].find(
      (b) => b.textContent?.trim() === SUGGESTIONS[0],
    )!;
    suggestion.click();

    await vi.waitFor(() => expect(element.querySelector('.answer-text')?.textContent).toContain('5 160,00 €'), {
      timeout: 3000,
    });
    expect(element.querySelector('.source-open .source-title')?.textContent).toContain('Facture F-2026-0142');
  });
});
