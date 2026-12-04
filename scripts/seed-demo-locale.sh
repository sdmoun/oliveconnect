#!/bin/sh
# seed-demo-locale.sh — recrée les deux comptes agriculteur de démo et leurs vergers, pour
# que backend/data-import/meteo.json et capteurs-maturite.json (qui référencent
# agriculteur1@oliveconnect.tn / agriculteur2@oliveconnect.tn) résolvent correctement.
#
# Contexte (docs/deployment/donnees-demo.md) : ces fichiers référençaient auparavant de
# vraies adresses email personnelles ; remplacées par ces deux comptes de démo dans le HEAD
# (l'historique Git, lui, n'est pas réécrit). Un compte agriculteur ne peut être créé que via
# l'inscription publique (POST /api/auth/inscription, jamais par un admin — voir
# UtilisateurService.ROLES_CREABLES_PAR_ADMIN), donc ce script passe par la vraie API REST
# (exerce les règles métier réelles), pas une insertion Mongo directe.
#
# Usage : docker compose up -d puis ./scripts/seed-demo-locale.sh
# (lit OLIVECONNECT_ADMIN_EMAIL/MOTDEPASSE depuis .env à la racine du projet)
#
# Pacing volontaire (~13s) entre les appels à /api/auth/* : ces routes sont limitées à 5
# requêtes/minute/IP par nginx (+ burst=5 nodelay, soit 6 requêtes immédiates avant blocage —
# voir docs/deployment/serveur-web.md). Un espacement de 13s n'est pas strictement requis vu
# cette rafale, mais ce script appelle /api/auth/ six fois au total (connexion admin, 2
# inscriptions, 2 connexions agriculteur) — sans ce délai, un rejeu rapproché du script
# consommerait toute la rafale et se bloquerait lui-même en 429.

set -eu

BASE_URL="${BASE_URL:-https://localhost}"
CURL="curl -sk"
MOT_DE_PASSE_DEMO="DemoAgri2026!"

# Charge .env (ADMIN_EMAIL/MOTDEPASSE) s'il existe, sans l'exporter dans l'environnement
# du shell appelant.
if [ -f .env ]; then
    set -a
    . ./.env
    set +a
fi
ADMIN_EMAIL="${OLIVECONNECT_ADMIN_EMAIL:?définir OLIVECONNECT_ADMIN_EMAIL (.env ou variable d'environnement)}"
ADMIN_MOTDEPASSE="${OLIVECONNECT_ADMIN_MOTDEPASSE:?définir OLIVECONNECT_ADMIN_MOTDEPASSE (.env ou variable d'environnement)}"

extraire_token() {
    # Extrait "token":"..." d'une réponse JSON sans dépendance à jq (pas garanti présent).
    sed -n 's/.*"token":"\([^"]*\)".*/\1/p'
}

attendre_zone_auth() {
    echo "  (attente 13s — zone_auth, 5 req/min/IP)"
    sleep 13
}

connecter() {
    email="$1"
    motDePasse="$2"
    $CURL -X POST "$BASE_URL/api/auth/login" \
        -H "Content-Type: application/json" \
        -d "{\"email\":\"$email\",\"motDePasse\":\"$motDePasse\"}" \
    | extraire_token
}

echo "1/7 — connexion admin ($ADMIN_EMAIL)"
ADMIN_TOKEN=$(connecter "$ADMIN_EMAIL" "$ADMIN_MOTDEPASSE")
[ -n "$ADMIN_TOKEN" ] || { echo "Échec de connexion admin — vérifier .env" >&2; exit 1; }

inscrire_agriculteur() {
    prenom="$1"; email="$2"; tel="$3"
    $CURL -X POST "$BASE_URL/api/auth/inscription" \
        -H "Content-Type: application/json" \
        -d "{\"nom\":\"Demo\",\"prenom\":\"$prenom\",\"email\":\"$email\",\"motDePasse\":\"$MOT_DE_PASSE_DEMO\",\"telephone\":\"$tel\"}" \
        -o /dev/null -w "%{http_code}"
}

echo "2/7 — inscription agriculteur1@oliveconnect.tn"
attendre_zone_auth
CODE=$(inscrire_agriculteur "Agriculteur1" "agriculteur1@oliveconnect.tn" "20000001")
echo "  statut: $CODE (201 = créé, 409 = déjà existant, les deux sont normaux à un rejeu)"

echo "3/7 — inscription agriculteur2@oliveconnect.tn"
attendre_zone_auth
CODE=$(inscrire_agriculteur "Agriculteur2" "agriculteur2@oliveconnect.tn" "20000002")
echo "  statut: $CODE"

echo "4/7 — validation des deux comptes par l'admin (pas sur /api/auth/, pas de limite stricte)"
EN_ATTENTE=$($CURL "$BASE_URL/api/utilisateurs/demandes-en-attente" -H "Authorization: Bearer $ADMIN_TOKEN")
for EMAIL in agriculteur1@oliveconnect.tn agriculteur2@oliveconnect.tn; do
    ID=$(echo "$EN_ATTENTE" | sed -n "s/.*\"id\":\"\([^\"]*\)\",\"nom\":\"Demo\",\"prenom\":\"[^\"]*\",\"email\":\"$EMAIL\".*/\1/p")
    if [ -n "$ID" ]; then
        $CURL -X PATCH "$BASE_URL/api/utilisateurs/$ID/valider" -H "Authorization: Bearer $ADMIN_TOKEN" -o /dev/null
        echo "  $EMAIL validé ($ID)"
    else
        echo "  $EMAIL : déjà validé ou introuvable en attente (normal à un rejeu)"
    fi
done

# Une variété de référence quelconque suffit (varietes.json importé au démarrage) : les
# vergers de démo n'ont pas besoin d'une variété précise, juste d'un varieteId valide.
VARIETE_ID=$($CURL "$BASE_URL/api/varietes-olive" -H "Authorization: Bearer $ADMIN_TOKEN" | sed -n 's/.*"id":"\([^"]*\)".*/\1/p' | head -1)
[ -n "$VARIETE_ID" ] || { echo "Aucune variété trouvée — varietes.json a-t-il bien été importé ?" >&2; exit 1; }

# Idempotent : un agriculteur ne voit que ses propres vergers (GET /api/vergers avec son
# propre jeton) — si un verger de ce nom existe déjà pour lui, on ne le recrée pas (la
# résolution nom+email de DonneeExterneImportService rejette tout nom dupliqué chez le même
# agriculteur, cf. ReceptionPressoirReglesTest / DonneeExterneImportServiceTest).
creer_verger() {
    token="$1"; nom="$2"; lon="$3"; lat="$4"; superficie="$5"
    EXISTANTS=$($CURL "$BASE_URL/api/vergers" -H "Authorization: Bearer $token")
    if echo "$EXISTANTS" | grep -qF "\"nom\":\"$nom\""; then
        echo "déjà existant, ignoré"
        return 0
    fi
    CODE=$($CURL -X POST "$BASE_URL/api/vergers" -H "Authorization: Bearer $token" -H "Content-Type: application/json" \
        -d "{\"nom\":\"$nom\",\"localisation\":{\"longitude\":$lon,\"latitude\":$lat},\"superficie\":$superficie,\"parcelles\":[{\"nom\":\"P1\",\"superficie\":$superficie,\"nombreArbres\":100,\"niveauMaturite\":0,\"varieteId\":\"$VARIETE_ID\"}]}" \
        -o /dev/null -w "%{http_code}")
    echo "statut: $CODE"
}

echo "5/7 — connexion agriculteur1 + vergers 'alibey' et 'verger sioud'"
attendre_zone_auth
T1=$(connecter agriculteur1@oliveconnect.tn "$MOT_DE_PASSE_DEMO")
[ -n "$T1" ] || { echo "Échec de connexion agriculteur1" >&2; exit 1; }
echo "  alibey: $(creer_verger "$T1" alibey 10.76 34.74 3.0)"
echo "  verger sioud: $(creer_verger "$T1" "verger sioud" 10.70 34.70 2.0)"

echo "6/7 — connexion agriculteur2 + verger 'vergerammouna'"
attendre_zone_auth
T2=$(connecter agriculteur2@oliveconnect.tn "$MOT_DE_PASSE_DEMO")
[ -n "$T2" ] || { echo "Échec de connexion agriculteur2" >&2; exit 1; }
echo "  vergerammouna: $(creer_verger "$T2" vergerammouna 10.72 34.72 2.5)"

echo ""
echo "7/7 — import des relevés météo/maturité (sinon ils ne seraient rattachés qu'au prochain"
echo "      passage planifié — l'import au démarrage du backend a tourné avant que ces vergers"
echo "      n'existent, d'où 'Aucune mesure de maturité' sur l'écran Mes vergers jusqu'ici)"
IMPORT_RESULTAT=$($CURL -X POST "$BASE_URL/api/donnees-externes/importer" -H "Authorization: Bearer $ADMIN_TOKEN")
echo "$IMPORT_RESULTAT"

echo ""
echo "Terminé."
