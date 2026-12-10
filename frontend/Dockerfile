# syntax=docker/dockerfile:1

# --- Étape 1 : build Angular (Node 24) ---------------------------------------------------------
FROM node:24-alpine AS build

WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npx ng build --configuration production

# --- Étape 2 : fichiers statiques servis par nginx, /api relayé vers le backend ---------------
FROM nginx:1.29-alpine AS runtime

LABEL org.opencontainers.image.title="doc-assistant-rag-frontend" \
      org.opencontainers.image.source="https://github.com/michael-sibony/doc-assistant-rag" \
      org.opencontainers.image.licenses="MIT"

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/frontend/browser /usr/share/nginx/html

EXPOSE 80
HEALTHCHECK --interval=10s --timeout=3s --retries=10 \
  CMD wget -qO /dev/null http://127.0.0.1/ || exit 1
