#!/bin/sh
# generer-certificat-local.sh — génère un certificat auto-signé pour le développement local
# (TLS_MODE=local, serveur-local.conf.template). Idempotent : ne régénère rien si un
# certificat existe déjà dans le dossier cible, pour qu'un `docker compose up` répété ne
# fasse pas sauter les navigateurs qui auraient déjà accepté l'exception de sécurité.
#
# Usage : ./generer-certificat-local.sh [dossier_de_sortie]
#   dossier_de_sortie par défaut : frontend/nginx/certs (jamais committé, voir .gitignore)
#
# Appelé automatiquement par le service "cert-init" de docker-compose.yml (un seul
# `docker compose up` suffit), mais reste exécutable directement si besoin (ex. régénérer un
# certificat après l'avoir supprimé manuellement).

set -eu

DOSSIER="${1:-frontend/nginx/certs}"
CERT="$DOSSIER/cert.pem"
CLE="$DOSSIER/key.pem"

if [ -f "$CERT" ] && [ -f "$CLE" ]; then
    echo "Certificat déjà présent dans $DOSSIER — rien à faire (supprimez les fichiers pour forcer une régénération)."
    exit 0
fi

mkdir -p "$DOSSIER"

# RSA 2048 bits, 365 jours, CN=localhost : suffisant pour un certificat de développement
# local, jamais destiné à être présenté à un vrai navigateur public (Render termine son
# propre TLS, ce certificat ne sert qu'en TLS_MODE=local).
openssl req -x509 -newkey rsa:2048 -nodes \
    -keyout "$CLE" -out "$CERT" \
    -days 365 \
    -subj "/CN=localhost" \
    -addext "subjectAltName=DNS:localhost,IP:127.0.0.1"

echo "Certificat auto-signé généré dans $DOSSIER (valide 365 jours)."
