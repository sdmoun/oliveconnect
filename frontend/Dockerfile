# syntax=docker/dockerfile:1

# ---- Build : compile le bundle Angular de production (ng build, défaut = configuration production) ----
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# ---- Runtime : nginx sert le bundle statique + reverse proxy /api vers le backend ----
FROM nginx:1.27-alpine
COPY --from=build /app/dist/frontend/browser /usr/share/nginx/html
# nginx:alpine traite automatiquement (docker-entrypoint.d/20-envsubst-on-templates.sh) tout
# fichier .template placé ici : substitue ${PORT}/${BACKEND_ORIGIN} par les variables
# d'environnement du conteneur, écrit le résultat dans conf.d/ — sans toucher aux variables
# nginx natives ($host, $remote_addr, ...), qui ne sont pas des variables d'environnement.
COPY nginx/default.conf.template /etc/nginx/templates/default.conf.template

# Valeurs par défaut pratiques pour un `docker run` local sans -e ; Render les injecte en
# déploiement (PORT automatiquement, BACKEND_ORIGIN = URL du service backend, sous-sprint 5).
ENV PORT=8080
ENV BACKEND_ORIGIN=http://localhost:8083

EXPOSE 8080
