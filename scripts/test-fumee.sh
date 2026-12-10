#!/bin/sh
# Parcours de bout en bout contre la pile lancée par Docker Compose (utilisé par la CI).
# Usage : sh scripts/test-fumee.sh [url-api] [url-interface]
set -eu

API="${1:-http://localhost:8080}"
WEB="${2:-http://localhost:4200}"

echo "1. Santé du backend"
curl -fsS "$API/actuator/health" | grep -q '"status":"UP"'

echo "2. Les six documents d'exemple sont indexés dans PostgreSQL"
count=$(curl -fsS "$API/api/documents" | grep -o '"passageCount"' | wc -l)
[ "$count" -eq 6 ] || { echo "6 documents attendus, $count trouvés"; exit 1; }

echo "3. Question avec réponse sourcée"
reponse=$(curl -fsS -X POST "$API/api/questions" -H 'Content-Type: application/json' \
  -d '{"question": "Quel est le montant TTC de la facture F-2026-0142 ?"}')
echo "$reponse" | grep -q '"status":"ANSWERED"'
echo "$reponse" | grep -q '5 160,00'
echo "$reponse" | grep -q '"cited":true'

echo "4. Question hors sujet : pas de réponse inventée"
curl -fsS -X POST "$API/api/questions" -H 'Content-Type: application/json' \
  -d '{"question": "Quelle est la recette de la tarte aux pommes ?"}' | grep -q '"status":"NOT_FOUND"'

echo "5. Documentation OpenAPI"
curl -fsS "$API/v3/api-docs" | grep -q '/api/questions'

echo "6. Interface Angular servie par nginx, /api relayé vers le backend"
curl -fsS "$WEB/" | grep -q '<app-root'
curl -fsS "$WEB/api/documents" | grep -q 'Facture F-2026-0142'

echo "Test de fumée réussi"
