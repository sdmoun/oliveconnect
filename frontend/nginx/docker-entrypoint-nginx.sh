#!/bin/sh
# docker-entrypoint-nginx.sh — choisit et rend la configuration nginx selon TLS_MODE, puis
# démarre nginx. Remplace le mécanisme d'envsubst automatique de l'image nginx officielle
# (docker-entrypoint.d/20-envsubst-on-templates.sh) : celui-ci traite indifféremment TOUS les
# fichiers .template qu'il trouve dans /etc/nginx/templates/, sans pouvoir choisir entre les
# deux gabarits de bloc serveur (local vs render) — d'où les sources dans
# /etc/nginx/templates-src/ (hors du dossier auto-traité) et ce script qui fait le tri.
#
# TLS_MODE=local  (défaut, docker-compose) : certificat auto-signé, redirection 80->443, HSTS court.
# TLS_MODE=render : Render termine le TLS en amont, un seul port (${PORT}), HSTS long, IP réelle via X-Forwarded-For.

set -eu

TLS_MODE="${TLS_MODE:-local}"
SOURCES=/etc/nginx/templates-src
DEST=/etc/nginx/conf.d

mkdir -p "$DEST"
rm -f "$DEST"/*.conf

# global.conf : directives de contexte http{} (upstream, zones de rate limit, cache, gzip).
# Variable list explicite : envsubst ne substitue QUE ${BACKEND_HOST}/${BACKEND_PORT},
# toutes les variables nginx natives ($host, $binary_remote_addr, ...) restent intactes
# puisqu'elles ne font partie d'aucune liste de substitution demandée.
envsubst '${BACKEND_HOST} ${BACKEND_PORT}' \
  < "$SOURCES/global.conf.template" > "$DEST/global.conf"

# emplacements-partages.conf : règles communes aux deux modes (voir le fichier lui-même).
# Écrit directement sous /etc/nginx/ (pas conf.d, qui est réservé aux fichiers que le
# nginx.conf de base inclut automatiquement) : il est référencé par "include" explicite
# depuis le bloc serveur choisi ci-dessous, jamais inclus tout seul.
envsubst '${BACKEND_SCHEME} ${BACKEND_HOST}' \
  < "$SOURCES/emplacements-partages.conf.template" > /etc/nginx/emplacements-partages.conf

# Bloc(s) serveur : le gabarit choisi selon TLS_MODE, substitué puis écrit dans conf.d.
case "$TLS_MODE" in
  local)
    envsubst '' < "$SOURCES/serveur-local.conf.template" > "$DEST/serveur.conf"
    ;;
  render)
    envsubst '${PORT}' < "$SOURCES/serveur-render.conf.template" > "$DEST/serveur.conf"
    ;;
  *)
    echo "docker-entrypoint-nginx.sh: TLS_MODE invalide '$TLS_MODE' (attendu: local ou render)" >&2
    exit 1
    ;;
esac

exec nginx -g 'daemon off;'
