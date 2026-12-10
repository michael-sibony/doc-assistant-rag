// Copie les documents d'exemple du backend dans un module TypeScript pour la démonstration.
// Usage : npm run echantillons. La CI relance ce script et échoue si le fichier versionné diffère.
import { readFileSync, readdirSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const source = join(here, '..', '..', 'backend', 'src', 'main', 'resources', 'samples');
const target = join(here, '..', 'src', 'app', 'demo', 'sample-documents.generated.ts');

const samples = readdirSync(source)
  .filter((name) => name.endsWith('.txt'))
  .sort()
  .map((fileName) => ({ fileName, text: readFileSync(join(source, fileName), 'utf8') }));

const content = `// Fichier généré par scripts/generer-echantillons.mjs depuis backend/src/main/resources/samples.
// Ne pas modifier à la main. Documents d'une PME fictive, créés pour la démonstration.

export interface SampleDocument {
  fileName: string;
  text: string;
}

export const SAMPLE_DOCUMENTS: readonly SampleDocument[] = ${JSON.stringify(samples, null, 2)};
`;

writeFileSync(target, content);
console.log(`${samples.length} documents d'exemple écrits dans ${target}`);
