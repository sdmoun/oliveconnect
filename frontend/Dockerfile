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

# Sources des gabarits dans templates-src/ (PAS /etc/nginx/templates/) : ce dernier est
# traité automatiquement par l'entrypoint par défaut de l'image (docker-entrypoint.d/
# 20-envsubst-on-templates.sh), qui ne sait pas choisir entre les deux gabarits de bloc
# serveur (local/render) — docker-entrypoint-nginx.sh fait ce tri lui-même, voir ce fichier.
COPY nginx/global.conf.template /etc/nginx/templates-src/global.conf.template
COPY nginx/emplacements-partages.conf.template /etc/nginx/templates-src/emplacements-partages.conf.template
COPY nginx/serveur-local.conf.template /etc/nginx/templates-src/serveur-local.conf.template
COPY nginx/serveur-render.conf.template /etc/nginx/templates-src/serveur-render.conf.template
# Pas de ${VARIABLE} à substituer (seul $hsts_value, une variable nginx native fixée par
# "set" dans le bloc serveur, pas une variable d'environnement) : copié directement, pas
# besoin de passer par l'entrypoint/envsubst.
COPY nginx/en-tetes-securite.conf /etc/nginx/en-tetes-securite.conf
COPY nginx/docker-entrypoint-nginx.sh /docker-entrypoint-nginx.sh
RUN chmod +x /docker-entrypoint-nginx.sh \
    && rm -f /etc/nginx/conf.d/default.conf \
    && mkdir -p /var/cache/nginx/carte /etc/nginx/certs \
    && chown -R nginx:nginx /var/cache/nginx

# Valeurs par défaut pour un `docker run`/`docker compose up` local sans -e ; render.yaml les
# surcharge en déploiement (TLS_MODE=render, BACKEND_SCHEME=https, BACKEND_HOST/PORT résolus
# depuis le service backend — voir render.yaml et docs/deployment/serveur-web.md).
ENV TLS_MODE=local
ENV PORT=8080
ENV BACKEND_HOST=backend
ENV BACKEND_PORT=8083
ENV BACKEND_SCHEME=http

EXPOSE 80 443

ENTRYPOINT ["/docker-entrypoint-nginx.sh"]
