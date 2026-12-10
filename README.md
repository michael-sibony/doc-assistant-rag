# doc-assistant-rag

[![CI](https://github.com/michael-sibony/doc-assistant-rag/actions/workflows/ci.yml/badge.svg)](https://github.com/michael-sibony/doc-assistant-rag/actions/workflows/ci.yml)
[![Java](https://img.shields.io/badge/Java-21-E76F00)](backend/pom.xml)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F)](backend/pom.xml)
[![Angular](https://img.shields.io/badge/Angular-22-DD0031)](frontend/package.json)
[![pgvector](https://img.shields.io/badge/PostgreSQL-pgvector-336791)](docker-compose.yml)
[![Licence MIT](https://img.shields.io/badge/licence-MIT-green)](LICENSE)

Assistant documentaire pour une PME : on dépose des factures et des contrats (PDF ou texte), on pose
une question en français, et la réponse cite les passages dont elle est tirée. Quand les documents ne
contiennent pas la réponse, l'assistant le dit au lieu d'inventer.

- **Backend** Java 21 et Spring Boot 3.5 : API REST documentée (OpenAPI), extraction des PDF page par
  page (PDFBox), découpage en passages, embeddings, recherche vectorielle PostgreSQL + pgvector (index
  HNSW), génération de la réponse avec contrôle des citations.
- **Frontend** Angular 22 : composants autonomes, signaux, sans zone.js.
- **Livraison** : Docker Compose (une commande), GitHub Actions (tests, build, démarrage des images et
  test de fumée), démonstration en ligne sur Vercel.

**Démonstration en ligne : <https://doc-assistant-rag.vercel.app>**

> Projet personnel de démonstration. L'entreprise (Menuiserie Exemple), ses clients et ses
> fournisseurs sont fictifs, comme tous les documents d'exemple.

<p align="center">
  <img src="docs/capture-ordinateur.png" alt="Question sur le préavis de résiliation, réponse citant deux passages du contrat de maintenance, source dépliée avec les termes de la question surlignés" width="720">
  <img src="docs/capture-iphone.png" alt="Premier écran sur iPhone : titre, boutons vers le code et le contact, formulaire de question" width="240">
</p>

## Ce qui tourne vraiment, ce qui est simulé

| Partie | État |
|---|---|
| Ingestion PDF et texte, découpage, index pgvector, API REST | Réel. Testé en intégration continue contre un vrai PostgreSQL 17 + pgvector (Testcontainers), puis par un test de fumée sur la pile Docker Compose complète. |
| Mode `local` (par défaut) | Embeddings par hachage des termes et réponse extractive : déterministe, sans clé, sans réseau. Il retrouve les passages qui partagent le vocabulaire de la question et recopie les phrases utiles. Il ne connaît pas les synonymes et ne reformule pas. |
| Mode `openai` (vrai modèle de langage) | Client compatible OpenAI (embeddings et chat completions), activé par variables d'environnement. Le format des échanges est testé contre un serveur simulé ; aucun fournisseur réel n'est appelé en intégration continue. |
| Démonstration Vercel | L'interface Angular avec le moteur du mode `local` réécrit en TypeScript, exécuté dans le navigateur : pas de backend, pas de base, rien n'est envoyé à un serveur. Elle lit les fichiers texte ; les PDF passent par le backend Java. |

## Architecture

```mermaid
flowchart LR
  UI["Angular 22<br/>signaux, composants autonomes"]
  subgraph Backend["Spring Boot 3.5, Java 21"]
    API["API REST<br/>OpenAPI, RFC 9457"]
    ING["Ingestion<br/>PDFBox, découpage"]
    RAG["Circuit RAG<br/>seuil, reclassement, citations"]
    EMB[["Embedder"]]
    GEN[["AnswerGenerator"]]
  end
  DB[("PostgreSQL 17<br/>pgvector, HNSW")]
  LLM["API compatible OpenAI<br/>(facultative)"]

  UI -- "/api" --> API
  API --> ING
  ING --> EMB
  ING --> DB
  API --> RAG
  RAG --> EMB
  RAG -- "distance cosinus" --> DB
  RAG --> GEN
  EMB -. "mode openai" .-> LLM
  GEN -. "mode openai" .-> LLM
```

**Dépôt d'un document.** Le texte est extrait page par page (PDF) ou décodé (UTF-8, à défaut
Windows-1252), puis découpé en passages de 800 caractères au plus, sur des frontières de phrases, avec
un recouvrement de 150 caractères. Chaque passage est vectorisé précédé du titre du document, puis
enregistré avec sa page d'origine. Un fichier déjà déposé (même empreinte SHA-256) est refusé.

**Une question.**

1. La question est vectorisée.
2. pgvector ramène les 12 passages les plus proches (distance cosinus, index HNSW).
3. Les passages sous le seuil de similarité sont écartés. S'il n'en reste aucun, la réponse est « pas
   dans les documents », sans même appeler le générateur.
4. Les candidats sont reclassés avec un bonus par terme de la question présent dans le titre du
   document : les embeddings distinguent mal deux références proches comme F-2026-0142 et F-2026-0157.
   Les 4 premiers sont retenus.
5. Le générateur rédige la réponse en citant les passages par leur numéro, [1], [2]... Un renvoi vers
   un passage qui n'a pas été consulté est retiré du texte.

## Démarrer

```bash
docker compose up --build
```

- Interface : <http://localhost:4200>
- API : <http://localhost:8080/api>
- Swagger UI : <http://localhost:8080/swagger-ui.html>

Au premier démarrage, les six documents de la PME fictive sont indexés. L'intégration continue lance
exactement cette commande, puis le parcours [`scripts/test-fumee.sh`](scripts/test-fumee.sh).

Sans Docker (JDK 21 et Node 24) :

```bash
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=memory   # stockage en mémoire, sans base
cd frontend && npm ci && npm start                                         # http://localhost:4200, /api relayé vers le port 8080
```

`npm run start:demo` lance la démonstration autonome, sans backend.

## Brancher un vrai modèle de langage

| Variable | Défaut | Rôle |
|---|---|---|
| `LLM_PROVIDER` | `local` | `local` ou `openai` (toute API au format OpenAI) |
| `LLM_BASE_URL` | `https://api.openai.com/v1` | adresse de l'API ; un serveur local (Ollama, vLLM) convient |
| `LLM_API_KEY` | vide | clé du fournisseur, jamais versionnée |
| `LLM_CHAT_MODEL` | `gpt-4.1-mini` | modèle qui rédige les réponses |
| `LLM_EMBEDDING_MODEL` | `text-embedding-3-small` | modèle d'embeddings |
| `LLM_EMBEDDING_DIMENSIONS` | `384` | dimension des vecteurs, fixée dans le schéma |
| `LLM_TEMPERATURE` | non envoyée | certains modèles n'acceptent que la valeur par défaut |
| `RAG_MIN_SCORE` | `0.12` | similarité minimale d'un passage, à relever avec un vrai modèle d'embeddings |

```bash
cp .env.example .env    # puis renseigner LLM_API_KEY
docker compose up --build
```

La dimension des vecteurs est inscrite dans le schéma à la création de la base : changer de modèle
d'embeddings impose de repartir d'une base vide (`docker compose down --volumes`). Le paramètre
`dimensions` est envoyé à l'API ; les modèles `text-embedding-3` l'acceptent.

## API

| Méthode | Route | Rôle |
|---|---|---|
| `POST` | `/api/documents` | dépôt multipart (`file`, `type` et `title` facultatifs), 10 Mo au plus |
| `GET` | `/api/documents` | documents indexés, du plus récent au plus ancien |
| `GET` | `/api/documents/{id}` | un document |
| `GET` | `/api/documents/{id}/passages/{position}` | le texte d'un passage, par exemple une source citée |
| `DELETE` | `/api/documents/{id}` | supprime le document et ses passages |
| `POST` | `/api/questions` | `{"question": "...", "documentType": "INVOICE", "topK": 4}` |
| `GET` | `/actuator/health` | sondes de vivacité et de disponibilité |

```bash
curl -s -X POST http://localhost:8080/api/questions -H 'Content-Type: application/json' \
  -d '{"question": "Quel est le montant TTC de la facture F-2026-0142 ?"}'
```

Réponse réelle du mode local (extrait raccourci, sources 2 à 4 omises) :

```json
{
  "status": "ANSWERED",
  "answer": "Total TTC : 5 160,00 € [1]",
  "sources": [
    {
      "number": 1,
      "documentId": "23bfa651-5d45-4303-a46e-c68d722639f2",
      "documentTitle": "Facture F-2026-0142 de Menuiserie Exemple à Cabinet Alpha Conseil",
      "documentType": "INVOICE",
      "position": 0,
      "excerpt": "Facture F-2026-0142 de Menuiserie Exemple à Cabinet Alpha Conseil\n...",
      "score": 0.287,
      "cited": true
    }
  ],
  "generator": "extractif-local",
  "durationMs": 17
}
```

Les erreurs suivent la RFC 9457 (`application/problem+json`) avec un champ `code` stable :
`validation` (400), `document_introuvable` (404), `document_en_double` (409),
`format_non_pris_en_charge` (415), `document_illisible` (422), `fournisseur_indisponible` (503).

## Tests

157 tests, joués à chaque push par GitHub Actions.

**Backend : 113 tests JUnit 5.** 93 tests unitaires et de couche web, qui tournent partout, et 20 tests
d'intégration sur un vrai PostgreSQL 17 + pgvector démarré par Testcontainers (ignorés sur un poste
sans Docker, toujours joués en intégration continue).

| Suite | Ce qu'elle vérifie |
|---|---|
| `TextExtractorTest`, `TextChunkerTest`, `SentencesTest` | vrais PDF générés en test, pages, encodages, PDF scanné ou corrompu, taille et recouvrement des passages |
| `TextNormalizerTest`, `HashingEmbedderTest` | normalisation du français, vecteurs normés, jeu de données partagé avec le frontend |
| `ExtractiveAnswerGeneratorTest`, `PromptBuilderTest`, `CitationParserTest` | choix des phrases, consignes au modèle, renvois inventés retirés |
| `OpenAiCompatibleClientTest` | contrat HTTP avec le fournisseur (serveur simulé), lots d'embeddings, erreurs 429 |
| `RagServiceTest` | seuil, refus sans appel au générateur, reclassement par titre, filtre par type |
| `DocumentServiceTest`, `DocumentTypeTest` | ingestion complète, doublons, titre et type devinés |
| `DocumentControllerTest`, `QuestionControllerTest` | contrat HTTP, validation, codes d'erreur |
| `InMemoryDocumentStoreTest`, `PgVectorDocumentStoreIT` | le même contrat de stockage joué contre la mémoire et contre pgvector |
| `MemoryProfileEndToEndTest`, `PostgresEndToEndIT` | parcours HTTP complets : questions de référence, dépôt d'un PDF puis question, doublon, suppression |

**Frontend : 44 tests Vitest** : moteur de démonstration, client HTTP, état en signaux, composants,
application complète.

**Parité entre le backend et la démonstration.** Les fichiers
`backend/src/test/resources/fixtures/hashing-embedder.json` et `questions.json` sont relus par les deux
suites : mêmes termes, mêmes vecteurs à 10⁻⁶ près, mêmes réponses tirées des mêmes documents pour les
dix questions de référence. Si l'une des deux implémentations change, une suite échoue.

```bash
cd backend && ./mvnw verify
cd frontend && npm run test:ci
```

## Décisions de conception

**pgvector plutôt qu'une base vectorielle dédiée.** Les documents, leurs métadonnées et leurs vecteurs
vivent dans la même base, avec les mêmes transactions, sauvegardes et contraintes. La suppression d'un
document emporte ses passages par clé étrangère.

**Un client HTTP écrit à la main plutôt que Spring AI.** Deux routes, un format que reprennent la plupart
des fournisseurs : une centaine de lignes testées contre un serveur simulé, sans dépendance de plus à
suivre. Spring AI deviendrait utile avec des outils, du streaming ou des fournisseurs aux formats
différents.

**Un mode local déterministe.** Les tests et la démonstration ne dépendent ni d'une clé, ni du réseau,
ni d'un modèle dont la réponse varie. Le circuit (seuil, reclassement, contrôle des citations) est le
même dans les deux modes ; seuls l'embedder et le générateur changent, derrière deux interfaces.

**Le titre du document est vectorisé avec chaque passage.** Le deuxième passage d'une facture ne
contient plus son numéro ; sans cet en-tête, il devient introuvable par sa référence.

**Deux garde-fous contre les réponses inventées.** Pas de génération sous le seuil de similarité ; le
modèle a pour consigne de répondre `INFORMATION_ABSENTE` quand les extraits ne suffisent pas ; ses
renvois sont contrôlés. Le prompt rappelle aussi que les extraits sont des données : une consigne
glissée dans un document déposé ne doit pas être appliquée.

**Java 21 là où il sert.** Records pour les données, interfaces scellées et filtrage par motif (`switch`
sur `Answer` et `Generation`), fils virtuels pour les requêtes HTTP entrantes et pour les lots
d'embeddings envoyés en parallèle, collections séquencées.

**Angular sans zone.js.** État de l'écran en signaux (`AssistantStore`), composants autonomes,
`input()` et `output()`, flux de contrôle `@if` et `@for`, détection de changements `OnPush`. L'accès
aux données passe par une classe abstraite `ApiClient` : le client HTTP en exploitation, le moteur en
TypeScript pour la démonstration, choisi par remplacement de fichier au build.

## Ce qui reste ouvert

- Pas d'OCR : un PDF scanné est refusé avec un message explicite.
- Le mode local ne connaît pas les synonymes (« réglée » et « payée ») : c'est le rôle d'un vrai modèle
  d'embeddings.
- Pas d'authentification ni de séparation entre clients : un seul espace documentaire.
- Le filtre par type s'applique après la recherche approchée HNSW. Sur un gros corpus, il faudrait
  activer le parcours itératif de pgvector (`hnsw.iterative_scan`) ou partitionner par type.
- Pas de réponse en flux (streaming).
- Le vrai fournisseur n'est pas appelé en intégration continue (coût, clé, réponses non déterministes).

## Structure

```text
backend/                       Java 21, Spring Boot 3.5, Maven
  src/main/java/io/github/michaelsibony/docassistant/
    document/                  documents, service d'ingestion, contrôleur REST
    ingestion/                 extraction PDF et texte, découpage en passages
    store/                     stockage : PostgreSQL + pgvector, ou mémoire
    llm/                       embedders, générateurs, client compatible OpenAI
    rag/                       circuit d'une question, citations, contrôleur REST
    web/                       erreurs RFC 9457
  src/main/resources/          configuration, migration Flyway, documents d'exemple
frontend/                      Angular 22
  src/app/core/                modèles, client HTTP
  src/app/demo/                moteur de démonstration (réécriture TypeScript du mode local)
  src/app/state/               état en signaux
  src/app/components/          question, réponse et sources, documents
docker-compose.yml             PostgreSQL + pgvector, backend, frontend (nginx)
scripts/test-fumee.sh          parcours de bout en bout joué par la CI
```

---

Michael Sibony, [sibony.vercel.app](https://sibony.vercel.app). Code sous licence MIT.
