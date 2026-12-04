#!/bin/sh
# verifier-nginx.sh — exécute les commandes de preuve de docs/deployment/serveur-web.md
# contre une instance locale (docker compose up -d) et affiche OK/ÉCHEC pour chaque mesure.
# Usage : ./scripts/verifier-nginx.sh   (depuis la racine du projet, pile docker compose démarrée)
#
# Ne couvre pas la vérification manuelle de la CSP dans un vrai navigateur (une CSP qui
# bloque une ressource ne se manifeste que dans la console du navigateur, pas dans les
# en-têtes HTTP) — voir docs/deployment/serveur-web.md § Vérification manuelle obligatoire.

set -u

BASE_URL="${BASE_URL:-https://localhost}"
OK=0
ECHEC=0

rapporter_ok() {
    OK=$((OK + 1))
    printf '[OK]     %s\n' "$1"
}

rapporter_echec() {
    ECHEC=$((ECHEC + 1))
    printf '[ECHEC]  %s (%s)\n' "$1" "$2"
}

verifier_code() {
    # verifier_code "libellé" "code attendu" "commande curl produisant %{http_code}"
    libelle="$1"; attendu="$2"; obtenu="$3"
    if [ "$obtenu" = "$attendu" ]; then
        rapporter_ok "$libelle"
    else
        rapporter_echec "$libelle" "attendu $attendu, obtenu $obtenu"
    fi
}

echo "=== Vérification de la configuration Nginx (docs/deployment/serveur-web.md) ==="
echo "Cible : $BASE_URL"
echo ""

# --- 1. Redirection HTTP -> HTTPS ---
REP=$(curl -s -o /dev/null -w "%{http_code} %{redirect_url}" --max-redirs 0 "http://localhost/")
CODE=$(echo "$REP" | cut -d' ' -f1)
LOC=$(echo "$REP" | cut -d' ' -f2)
if [ "$CODE" = "301" ] && echo "$LOC" | grep -q "^https://"; then
    rapporter_ok "1. Redirection 80 -> 443 (301 vers $LOC)"
else
    rapporter_echec "1. Redirection 80 -> 443" "code=$CODE location=$LOC"
fi

# --- 2. HSTS ---
HSTS=$(curl -sk -D - -o /dev/null "$BASE_URL/" | grep -i '^strict-transport-security:' | tr -d '\r')
if [ -n "$HSTS" ]; then
    rapporter_ok "2. HSTS présent ($HSTS)"
else
    rapporter_echec "2. HSTS présent" "en-tête absent"
fi

# --- 3. Rate limit /api/auth/ : burst=5 nodelay -> 6 requêtes passent, la 7e est 429 ---
# (limité à 7 requêtes au total, voir docs/deployment/serveur-web.md § Sécurité de la démo)
echo ""
echo "3. Rate limit /api/auth/ (5 req/min/IP, burst=5 nodelay) :"
RAFALE_RESPECTEE=1
SEPT_EST_429=0
TMP_HDR=$(mktemp)
TMP_BODY=$(mktemp)
i=1
while [ "$i" -le 7 ]; do
    if [ "$i" -lt 7 ]; then
        CODE=$(curl -sk -o /dev/null -w "%{http_code}" -X POST -H "Content-Type: application/json" \
            -d '{"email":"verifier-nginx@test.invalid","motDePasse":"x"}' "$BASE_URL/api/auth/login")
        [ "$CODE" = "429" ] && RAFALE_RESPECTEE=0
    else
        # 7e requête : on capture aussi les en-têtes/corps pour la preuve #3bis (JSON).
        CODE=$(curl -sk -D "$TMP_HDR" -o "$TMP_BODY" -w "%{http_code}" -X POST -H "Content-Type: application/json" \
            -d '{"email":"verifier-nginx@test.invalid","motDePasse":"x"}' "$BASE_URL/api/auth/login")
        [ "$CODE" = "429" ] && SEPT_EST_429=1
    fi
    echo "   requête $i: $CODE"
    i=$((i + 1))
done
if [ "$RAFALE_RESPECTEE" = "1" ] && [ "$SEPT_EST_429" = "1" ]; then
    rapporter_ok "3. Rate limit /api/auth/ (6 premières passent, 7e = 429)"
else
    rapporter_echec "3. Rate limit /api/auth/" "rafale respectée=$RAFALE_RESPECTEE (attendu 1), 7e=429 observé=$SEPT_EST_429 (attendu 1)"
fi

# --- 3bis. Corps JSON sur le 429 (pas du HTML) ---
CT=$(grep -i '^content-type:' "$TMP_HDR" | tr -d '\r')
BODY_429=$(cat "$TMP_BODY")
rm -f "$TMP_HDR" "$TMP_BODY"
if echo "$CT" | grep -qi "application/json" && echo "$BODY_429" | grep -q '"message"'; then
    rapporter_ok "3bis. Corps JSON sur 429 ($CT, $BODY_429)"
else
    rapporter_echec "3bis. Corps JSON sur 429" "content-type=$CT corps=$BODY_429"
fi

echo "   Attente de 15 s pour ne pas bloquer une connexion juste après ce test (voir docs/deployment/serveur-web.md § Sécurité de la démo)..."
sleep 15

# --- 4. Rate limit /api/ général (30 requêtes concurrentes) ---
# Un fichier par requête (pas un fichier partagé) : des écritures concurrentes de 30
# processus dans le même fichier via >> se sont révélées perdues (course) lors des tests.
echo ""
echo "4. Rate limit /api/ général (120 req/min/IP, plus permissif) :"
TMP_DIR=$(mktemp -d)
i=1
while [ "$i" -le 30 ]; do
    curl -sk -o /dev/null -w "%{http_code}" "$BASE_URL/api/vergers" > "$TMP_DIR/$i" &
    i=$((i + 1))
done
wait
NB429=$(grep -l '^429$' "$TMP_DIR"/* 2>/dev/null | wc -l)
NBAUTRE=$(grep -L '^429$' "$TMP_DIR"/* 2>/dev/null | wc -l)
rm -rf "$TMP_DIR"
echo "   $NBAUTRE requêtes passées, $NB429 rejetées (429)"
if [ "$NB429" -gt 0 ] && [ "$NBAUTRE" -gt 0 ]; then
    rapporter_ok "4. Rate limit /api/ général (limite atteinte sans tout bloquer)"
else
    rapporter_echec "4. Rate limit /api/ général" "$NBAUTRE passées, $NB429 rejetées (attendu : les deux > 0)"
fi

# --- 5-9. En-têtes ---
echo ""
ENTETES=$(curl -sk -D - -o /dev/null "$BASE_URL/")
SERVEUR=$(echo "$ENTETES" | grep -i '^server:' | tr -d '\r')
if echo "$SERVEUR" | grep -qiv '/'; then
    rapporter_ok "5. server_tokens off ($SERVEUR, pas de numéro de version)"
else
    rapporter_echec "5. server_tokens off" "$SERVEUR"
fi

verifier_entete() {
    nom="$1"; motif="$2"
    if echo "$ENTETES" | grep -qi "^$nom:.*$motif"; then
        rapporter_ok "$3"
    else
        rapporter_echec "$3" "en-tête $nom absent ou incorrect"
    fi
}
verifier_entete "X-Content-Type-Options" "nosniff" "6. X-Content-Type-Options"
verifier_entete "X-Frame-Options" "DENY" "7. X-Frame-Options"
verifier_entete "Referrer-Policy" "strict-origin-when-cross-origin" "8. Referrer-Policy"
verifier_entete "Content-Security-Policy" "default-src" "9. Content-Security-Policy"

# --- 10. Fichiers cachés refusés ---
CODE=$(curl -sk -o /dev/null -w "%{http_code}" "$BASE_URL/.env")
verifier_code "10. Fichiers cachés refusés (/.env)" "404" "$CODE"

# --- 11. /actuator/health autorisé, /actuator refusé ---
CODE=$(curl -sk -o /dev/null -w "%{http_code}" "$BASE_URL/actuator/health")
verifier_code "11a. /actuator/health accessible" "200" "$CODE"
CODE=$(curl -sk -o /dev/null -w "%{http_code}" "$BASE_URL/actuator")
verifier_code "11b. /actuator (général) refusé" "404" "$CODE"

# --- 12. Swagger refusé ---
CODE=$(curl -sk -o /dev/null -w "%{http_code}" "$BASE_URL/swagger-ui/index.html")
verifier_code "12. Swagger refusé" "404" "$CODE"

# --- 13. client_max_body_size (+ corps JSON sur le 413, même piège que le 429 — voir #3bis) ---
TMP_HDR13=$(mktemp)
TMP_BODY13=$(mktemp)
CODE=$(dd if=/dev/zero bs=1M count=2 2>/dev/null | curl -sk -X POST -D "$TMP_HDR13" -o "$TMP_BODY13" -w "%{http_code}" \
    --data-binary @- "$BASE_URL/api/auth/login")
verifier_code "13. client_max_body_size (corps de 2 Mo)" "413" "$CODE"
CT13=$(grep -i '^content-type:' "$TMP_HDR13" | tr -d '\r')
BODY413=$(cat "$TMP_BODY13")
rm -f "$TMP_HDR13" "$TMP_BODY13"
if echo "$CT13" | grep -qi "application/json" && echo "$BODY413" | grep -q '"message"'; then
    rapporter_ok "13bis. Corps JSON sur 413 ($CT13, $BODY413)"
else
    rapporter_echec "13bis. Corps JSON sur 413" "content-type=$CT13 corps=$BODY413"
fi

# --- 14. Timeouts (inspection de configuration, pas de proof HTTP simple) ---
CONTAINER=$(docker compose ps -q frontend 2>/dev/null)
if [ -n "$CONTAINER" ] && docker exec "$CONTAINER" sh -c "nginx -T 2>/dev/null | grep -q proxy_connect_timeout"; then
    rapporter_ok "14. Timeouts backend configurés (proxy_connect/send/read_timeout)"
else
    rapporter_echec "14. Timeouts backend configurés" "directive absente de la configuration rendue"
fi

# --- 15. gzip ---
JS_FICHIER=$(curl -sk "$BASE_URL/" | grep -oE 'main-[A-Za-z0-9]+\.js' | head -1)
if [ -n "$JS_FICHIER" ]; then
    ENCODAGE=$(curl -sk -H "Accept-Encoding: gzip" -D - -o /dev/null "$BASE_URL/$JS_FICHIER" | grep -i '^content-encoding:')
    if echo "$ENCODAGE" | grep -qi gzip; then
        rapporter_ok "15. gzip actif ($JS_FICHIER)"
    else
        rapporter_echec "15. gzip actif" "Content-Encoding absent ou différent de gzip"
    fi
else
    rapporter_echec "15. gzip actif" "impossible de trouver le bundle JS principal dans index.html"
fi

# --- 16. Cache-Control immutable (asset versionné réel) ---
if [ -n "$JS_FICHIER" ]; then
    CC=$(curl -sk -D - -o /dev/null "$BASE_URL/$JS_FICHIER" | grep -i '^cache-control:')
    if echo "$CC" | grep -qi "immutable"; then
        rapporter_ok "16. Cache-Control immutable ($JS_FICHIER)"
    else
        rapporter_echec "16. Cache-Control immutable" "$CC"
    fi
else
    rapporter_echec "16. Cache-Control immutable" "bundle JS introuvable"
fi

# --- 17. Cache-Control no-cache (index.html) ---
CC=$(curl -sk -D - -o /dev/null "$BASE_URL/" | grep -i '^cache-control:')
if echo "$CC" | grep -qi "no-cache"; then
    rapporter_ok "17. Cache-Control no-cache (index.html)"
else
    rapporter_echec "17. Cache-Control no-cache (index.html)" "$CC"
fi

# --- 18. proxy_cache carte publique (MISS/EXPIRED puis HIT) ---
# EXPIRED (pas seulement MISS) est un résultat valide pour le premier appel : une entrée
# d'un test précédent peut déjà exister mais avoir dépassé sa validité de 30s (proxy_cache_valid).
C1=$(curl -sk -D - -o /dev/null "$BASE_URL/api/vergers/public/carte" | grep -i '^x-cache-status:' | tr -d '\r')
C2=$(curl -sk -D - -o /dev/null "$BASE_URL/api/vergers/public/carte" | grep -i '^x-cache-status:' | tr -d '\r')
if echo "$C1" | grep -qiE "MISS|EXPIRED" && echo "$C2" | grep -qi "HIT"; then
    rapporter_ok "18. proxy_cache carte publique ($C1 puis $C2)"
else
    rapporter_echec "18. proxy_cache carte publique" "$C1 / $C2 (attendu MISS ou EXPIRED puis HIT)"
fi

# --- 19. HTTP/2 (ALPN) ---
if command -v openssl >/dev/null 2>&1; then
    ALPN=$(echo | openssl s_client -connect localhost:443 -alpn h2 -servername localhost 2>/dev/null | grep -a -i "ALPN protocol")
    if echo "$ALPN" | grep -qi "h2"; then
        rapporter_ok "19. HTTP/2 négocié ($ALPN)"
    else
        rapporter_echec "19. HTTP/2 négocié" "$ALPN"
    fi
else
    rapporter_echec "19. HTTP/2 négocié" "openssl introuvable, impossible de vérifier"
fi

# --- 20. Keepalive vers le backend (inspection de configuration) ---
if [ -n "$CONTAINER" ] && docker exec "$CONTAINER" sh -c "grep -q 'keepalive 32' /etc/nginx/conf.d/global.conf 2>/dev/null"; then
    rapporter_ok "20. Keepalive vers le backend configuré"
else
    rapporter_echec "20. Keepalive vers le backend configuré" "directive absente de la configuration rendue"
fi

echo ""
echo "=== Résumé : $OK OK, $ECHEC ÉCHEC ==="
[ "$ECHEC" -eq 0 ]
