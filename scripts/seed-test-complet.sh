#!/bin/sh
# seed-test-complet.sh — crée un compte de test pour CHAQUE rôle de l'application et génère
# un jeu de données couvrant les principaux cas d'usage (récoltes à plusieurs statuts,
# tournée menée à terme avec réceptions pressoir, tournée annulée, alertes de chaque type
# traitées à chaque statut). Construit uniquement via la vraie API REST (comme
# seed-demo-locale.sh) : exerce les règles métier réelles plutôt que d'insérer en base.
#
# Usage : docker compose up -d puis ./scripts/seed-test-complet.sh
# (appelle seed-demo-locale.sh en premier — idempotent — puis complète avec les 4 rôles
# manquants et les données ci-dessous. Relançable : les créations déjà faites échouent
# proprement en 409/400 et sont signalées sans interrompre le script sauf si un identifiant
# nécessaire à la suite ne peut pas être récupéré.)
#
# Pacing (~13s) entre les appels /api/auth/* : même raison que seed-demo-locale.sh (zone
# nginx limitée à 5 req/min/IP + burst=5 nodelay). Ce script ajoute 7 appels /api/auth/
# (1 connexion admin + 6 connexions rôle) en plus des 5 déjà faits par seed-demo-locale.sh.

set -eu

BASE_URL="${BASE_URL:-https://localhost}"
CURL="curl -sk"

# Fuseau métier (Africa/Tunis), pas UTC : TourneeService compare dateTournee au jour
# calendaire Africa/Tunis (règle "une tournée ne peut pas démarrer avant son jour prévu",
# session du 05/12). Entre 00h et 01h heure de Tunis, UTC est encore la veille — un script
# qui calculerait "aujourd'hui" en UTC planifierait alors une tournée pour la veille et son
# propre démarrage échouerait aussitôt en 409.
jour_plus() { TZ=Africa/Tunis date -d "+$1 day" +%Y-%m-%d; }
AUJOURDHUI=$(jour_plus 0)
DEMAIN=$(jour_plus 1)

if [ -f .env ]; then
    set -a
    . ./.env
    set +a
fi
ADMIN_EMAIL="${OLIVECONNECT_ADMIN_EMAIL:?définir OLIVECONNECT_ADMIN_EMAIL (.env ou variable d'environnement)}"
ADMIN_MOTDEPASSE="${OLIVECONNECT_ADMIN_MOTDEPASSE:?définir OLIVECONNECT_ADMIN_MOTDEPASSE (.env ou variable d'environnement)}"
MOT_DE_PASSE_DEMO_AGRI="DemoAgri2026!"

extraire_token() { sed -n 's/.*"token":"\([^"]*\)".*/\1/p'; }
extraire_id() { sed -n 's/.*"id":"\([^"]*\)".*/\1/p' | head -1; }
attendre_zone_auth() { echo "  (attente 13s — zone_auth, 5 req/min/IP)"; sleep 13; }

connecter() {
    $CURL -X POST "$BASE_URL/api/auth/login" -H "Content-Type: application/json" \
        -d "{\"email\":\"$1\",\"motDePasse\":\"$2\"}" | extraire_token
}

obtenir_id_verger() {
    # Même convention que seed-demo-locale.sh : "id" suivi immédiatement de "nom" dans le
    # JSON sérialisé par VergerResponse, exploitable sans jq.
    token="$1"; nom="$2"
    $CURL "$BASE_URL/api/vergers" -H "Authorization: Bearer $token" \
        | sed -n "s/.*\"id\":\"\([^\"]*\)\",\"nom\":\"$nom\".*/\1/p" | head -1
}

obtenir_id_pressoir() {
    # "id" suivi de "nom" dans PressoirResponse — même convention.
    token="$1"; nom="$2"
    $CURL "$BASE_URL/api/pressoirs" -H "Authorization: Bearer $token" \
        | sed -n "s/.*\"id\":\"\([^\"]*\)\",\"nom\":\"$nom\".*/\1/p" | head -1
}

obtenir_ids_ressources_type() {
    # Renvoie, un par ligne, les id de toutes les ressources d'un type donné, dans l'ordre
    # où l'API les renvoie (= ordre de backend/data-import/ressources.json). Volontairement
    # pas de filtrage par libellé ici : certains libellés contiennent des caractères
    # accentués, et un accent passé en argument à curl -d a causé une corruption UTF-8 lors
    # d'un essai précédent sur cette machine (curl -> "JSON parse error: Invalid UTF-8
    # middle byte") — on sélectionne donc par position plutôt que par correspondance de
    # texte accentué.
    token="$1"; type="$2"
    $CURL "$BASE_URL/api/ressources?type=$type" -H "Authorization: Bearer $token" \
        | grep -o '"id":"[^"]*"' | sed 's/"id":"//;s/"$//'
}

exiger() {
    # Arrête le script avec un message clair si une extraction d'id a échoué : tout le
    # reste du script dépend de ces identifiants.
    [ -n "$1" ] || { echo "ÉCHEC : $2" >&2; exit 1; }
}

echo "=== 0/9 — comptes agriculteur + vergers de démo (seed-demo-locale.sh) ==="
./scripts/seed-demo-locale.sh

echo ""
echo "=== 1/9 — connexion admin ==="
ADMIN_TOKEN=$(connecter "$ADMIN_EMAIL" "$ADMIN_MOTDEPASSE")
exiger "$ADMIN_TOKEN" "connexion admin"

echo ""
echo "=== 2/9 — pressoir : réutilisation de celui déjà fourni par backend/data-import/pressoirs.json ==="
# Pas de création : l'import au démarrage du backend fournit déjà "Pressoir Sfax Centre" et
# "Pressoir Sfax Sud" (visible dans la capacité disponible interrogée ci-dessous) — créer un
# pressoir de test en plus n'apporterait rien et dupliquerait des données de démo existantes.
PRESSOIR_ID=$(obtenir_id_pressoir "$ADMIN_TOKEN" "Pressoir Sfax Centre")
exiger "$PRESSOIR_ID" "recherche du pressoir 'Pressoir Sfax Centre' (import au démarrage a-t-il bien tourné ?)"
echo "  pressoir réutilisé: $PRESSOIR_ID"

echo ""
echo "=== 3/9 — création des 4 comptes de rôle manquants (admin, pas sur /api/auth/) ==="
creer_utilisateur() {
    # $1=json supplémentaire déjà formé pour le champ role (+pressoirId si besoin)
    $CURL -X POST "$BASE_URL/api/utilisateurs" -H "Authorization: Bearer $ADMIN_TOKEN" \
        -H "Content-Type: application/json" -d "$1" -o /dev/null -w "%{http_code}"
}
echo "  responsable.collecte@oliveconnect.tn : $(creer_utilisateur '{"nom":"Ben Salah","prenom":"Responsable","email":"responsable.collecte@oliveconnect.tn","motDePasse":"TestCollecte2026!","telephone":"20000010","role":"RESPONSABLE_COLLECTE"}')"
echo "  chef.equipe@oliveconnect.tn : $(creer_utilisateur '{"nom":"Trabelsi","prenom":"Chef","email":"chef.equipe@oliveconnect.tn","motDePasse":"TestChef2026!","telephone":"20000011","role":"CHEF_EQUIPE"}')"
echo "  responsable.logistique@oliveconnect.tn : $(creer_utilisateur '{"nom":"Gharbi","prenom":"Responsable","email":"responsable.logistique@oliveconnect.tn","motDePasse":"TestLogistique2026!","telephone":"20000012","role":"RESPONSABLE_LOGISTIQUE"}')"
echo "  responsable.pressoir@oliveconnect.tn : $(creer_utilisateur "{\"nom\":\"Jlassi\",\"prenom\":\"Responsable\",\"email\":\"responsable.pressoir@oliveconnect.tn\",\"motDePasse\":\"TestPressoir2026!\",\"telephone\":\"20000013\",\"role\":\"RESPONSABLE_PRESSOIR\",\"pressoirId\":\"$PRESSOIR_ID\"}")"
echo "  (statut 201 = créé, 409 = déjà existant, les deux sont normaux à un rejeu)"

echo ""
echo "=== 4/9 — connexion des 6 comptes nécessaires à la suite ==="
attendre_zone_auth; COLLECTE_TOKEN=$(connecter responsable.collecte@oliveconnect.tn "TestCollecte2026!")
exiger "$COLLECTE_TOKEN" "connexion responsable.collecte"
attendre_zone_auth; CHEF_TOKEN=$(connecter chef.equipe@oliveconnect.tn "TestChef2026!")
exiger "$CHEF_TOKEN" "connexion chef.equipe"
attendre_zone_auth; LOGISTIQUE_TOKEN=$(connecter responsable.logistique@oliveconnect.tn "TestLogistique2026!")
exiger "$LOGISTIQUE_TOKEN" "connexion responsable.logistique"
attendre_zone_auth; PRESSOIR_TOKEN=$(connecter responsable.pressoir@oliveconnect.tn "TestPressoir2026!")
exiger "$PRESSOIR_TOKEN" "connexion responsable.pressoir"
attendre_zone_auth; AGRI1_TOKEN=$(connecter agriculteur1@oliveconnect.tn "$MOT_DE_PASSE_DEMO_AGRI")
exiger "$AGRI1_TOKEN" "connexion agriculteur1"
attendre_zone_auth; AGRI2_TOKEN=$(connecter agriculteur2@oliveconnect.tn "$MOT_DE_PASSE_DEMO_AGRI")
exiger "$AGRI2_TOKEN" "connexion agriculteur2"

# CHEF_ID nécessaire pour planifier une tournée (chefEquipeId) : récupéré via la connexion
# ci-dessus, pas de nouvel appel /api/auth/.
CHEF_ID=$($CURL "$BASE_URL/api/utilisateurs?role=CHEF_EQUIPE" -H "Authorization: Bearer $ADMIN_TOKEN" \
    | sed -n 's/.*"id":"\([^"]*\)","nom":"Trabelsi".*/\1/p' | head -1)
exiger "$CHEF_ID" "récupération de l'id chef.equipe"

echo ""
echo "=== 5/9 — ressources : réutilisation de la flotte déjà fournie par ressources.json ==="
# Même logique que pour le pressoir (étape 2/9) : backend/data-import/ressources.json fournit
# déjà 3 ouvriers, 2 tracteurs, 2 bennes et 3 matériels — on les réutilise au lieu d'en créer
# de nouveaux. On ne garde qu'un PATCH de statut (responsable.logistique) sur deux ressources
# NON utilisées plus bas, pour montrer MAINTENANCE/INDISPONIBLE en plus de DISPONIBLE.
BENNE_IDS=$(obtenir_ids_ressources_type "$LOGISTIQUE_TOKEN" BENNE)
TRACTEUR_IDS=$(obtenir_ids_ressources_type "$LOGISTIQUE_TOKEN" TRACTEUR)
OUVRIER_IDS=$(obtenir_ids_ressources_type "$LOGISTIQUE_TOKEN" OUVRIER)
MATERIEL_IDS=$(obtenir_ids_ressources_type "$LOGISTIQUE_TOKEN" MATERIEL)
BENNE1_ID=$(echo "$BENNE_IDS" | sed -n '1p')               # "Benne 1"
TRACTEUR1_ID=$(echo "$TRACTEUR_IDS" | sed -n '1p')          # "Tracteur Massey 1" — utilisé par les tournées
TRACTEUR_RESERVE_ID=$(echo "$TRACTEUR_IDS" | sed -n '2p')   # "Tracteur Massey 2" — laissé de côté, sert à la démo de statut
OUVRIER1_ID=$(echo "$OUVRIER_IDS" | sed -n '1p')            # "Ouvrier équipe A"
MATERIEL_RESERVE_ID=$(echo "$MATERIEL_IDS" | sed -n '2p')   # "Vibreur électrique 1" ou 2 selon l'ordre renvoyé — sert à la démo de statut
exiger "$BENNE1_ID" "recherche d'une ressource BENNE existante"
exiger "$TRACTEUR1_ID" "recherche d'une 1re ressource TRACTEUR existante"
exiger "$OUVRIER1_ID" "recherche d'une ressource OUVRIER existante"
exiger "$TRACTEUR_RESERVE_ID" "recherche d'une 2e ressource TRACTEUR existante"
exiger "$MATERIEL_RESERVE_ID" "recherche d'une 2e ressource MATERIEL existante"
echo "  Benne=$BENNE1_ID Tracteur=$TRACTEUR1_ID Ouvrier=$OUVRIER1_ID"
$CURL -X PATCH "$BASE_URL/api/ressources/$TRACTEUR_RESERVE_ID/statut?statut=INDISPONIBLE" -H "Authorization: Bearer $LOGISTIQUE_TOKEN" -o /dev/null
$CURL -X PATCH "$BASE_URL/api/ressources/$MATERIEL_RESERVE_ID/statut?statut=MAINTENANCE" -H "Authorization: Bearer $LOGISTIQUE_TOKEN" -o /dev/null
echo "  2e tracteur -> INDISPONIBLE, 2e matériel -> MAINTENANCE (variété de StatutRessource)"

echo ""
echo "=== 6/9 — récoltes (agriculteurs) sur les 3 vergers de démo ==="
ALIBEY_ID=$(obtenir_id_verger "$AGRI1_TOKEN" alibey)
SIOUD_ID=$(obtenir_id_verger "$AGRI1_TOKEN" "verger sioud")
AMMOUNA_ID=$(obtenir_id_verger "$AGRI2_TOKEN" vergerammouna)
exiger "$ALIBEY_ID" "id du verger alibey"
exiger "$SIOUD_ID" "id du verger verger sioud"
exiger "$AMMOUNA_ID" "id du verger vergerammouna"

creer_recolte() {
    token="$1"; vergerId="$2"; type="$3"; date="$4"; qte="$5"
    $CURL -X POST "$BASE_URL/api/recoltes" -H "Authorization: Bearer $token" \
        -H "Content-Type: application/json" \
        -d "{\"vergerId\":\"$vergerId\",\"type\":\"$type\",\"dateSouhaitee\":\"$date\",\"quantiteEstimee\":$qte}" \
        | extraire_id
}
R_A=$(creer_recolte "$AGRI1_TOKEN" "$ALIBEY_ID" URGENTE "$(jour_plus 1)T08:00:00Z" 300)
R_B=$(creer_recolte "$AGRI1_TOKEN" "$SIOUD_ID" PLANIFIEE "${AUJOURDHUI}T07:00:00Z" 800)
R_C=$(creer_recolte "$AGRI2_TOKEN" "$AMMOUNA_ID" PLANIFIEE "$(jour_plus 2)T07:00:00Z" 600)
R_D=$(creer_recolte "$AGRI1_TOKEN" "$ALIBEY_ID" PLANIFIEE "${DEMAIN}T07:00:00Z" 400)
R_E=$(creer_recolte "$AGRI2_TOKEN" "$AMMOUNA_ID" PLANIFIEE "$(jour_plus 3)T07:00:00Z" 250)
exiger "$R_A" "déclaration récolte A (alibey, restera VALIDEE via une alerte)"
exiger "$R_B" "déclaration récolte B (verger sioud, ira jusqu'à TERMINEE)"
exiger "$R_C" "déclaration récolte C (vergerammouna, sera ANNULEE)"
exiger "$R_D" "déclaration récolte D (alibey, tournée annulée -> revient à VALIDEE)"
exiger "$R_E" "déclaration récolte E (vergerammouna, restera DEMANDEE)"
echo "  R_A=$R_A R_B=$R_B R_C=$R_C R_D=$R_D R_E=$R_E"

patch() {
    # PATCH générique avec code HTTP affiché — plusieurs étapes précédentes ont échoué
    # silencieusement (-o /dev/null sans vérification) lors de la mise au point de ce
    # script ; toutes les PATCH mutant un statut affichent désormais leur code.
    url="$1"; token="$2"; body="${3:-}"
    if [ -n "$body" ]; then
        $CURL -X PATCH "$url" -H "Authorization: Bearer $token" -H "Content-Type: application/json" -d "$body" -o /dev/null -w "%{http_code}"
    else
        $CURL -X PATCH "$url" -H "Authorization: Bearer $token" -o /dev/null -w "%{http_code}"
    fi
}

echo "  validation (responsable.collecte) de B, C, D — A et E restent en attente pour la démo"
echo "    B: $(patch "$BASE_URL/api/recoltes/$R_B/valider" "$COLLECTE_TOKEN")  C: $(patch "$BASE_URL/api/recoltes/$R_C/valider" "$COLLECTE_TOKEN")  D: $(patch "$BASE_URL/api/recoltes/$R_D/valider" "$COLLECTE_TOKEN")"
echo "  annulation de C par l'agriculteur (statut final ANNULEE) : $(patch "$BASE_URL/api/recoltes/$R_C/annuler" "$AGRI2_TOKEN")"

echo ""
echo "=== 7/9 — tournée 1 (menée à terme avec réceptions pressoir) et tournée 2 (annulée) ==="
planifier_tournee() {
    token="$1"; date="$2"; recolteIds_json="$3"; ressources_json="$4"
    $CURL -X POST "$BASE_URL/api/tournees" -H "Authorization: Bearer $token" \
        -H "Content-Type: application/json" \
        -d "{\"dateTournee\":\"$date\",\"chefEquipeId\":\"$CHEF_ID\",\"recolteIds\":$recolteIds_json,\"ressources\":$ressources_json}" \
        | extraire_id
}
TOURNEE1_ID=$(planifier_tournee "$COLLECTE_TOKEN" "${AUJOURDHUI}T06:00:00Z" "[\"$R_B\"]" \
    "[{\"ressourceId\":\"$BENNE1_ID\",\"creneauDebut\":\"${AUJOURDHUI}T06:00:00Z\",\"creneauFin\":\"${AUJOURDHUI}T12:00:00Z\"},{\"ressourceId\":\"$TRACTEUR1_ID\",\"creneauDebut\":\"${AUJOURDHUI}T06:00:00Z\",\"creneauFin\":\"${AUJOURDHUI}T12:00:00Z\"},{\"ressourceId\":\"$OUVRIER1_ID\",\"creneauDebut\":\"${AUJOURDHUI}T06:00:00Z\",\"creneauFin\":\"${AUJOURDHUI}T12:00:00Z\"}]")
TOURNEE2_ID=$(planifier_tournee "$COLLECTE_TOKEN" "${DEMAIN}T06:00:00Z" "[\"$R_D\"]" \
    "[{\"ressourceId\":\"$BENNE1_ID\",\"creneauDebut\":\"${DEMAIN}T06:00:00Z\",\"creneauFin\":\"${DEMAIN}T12:00:00Z\"},{\"ressourceId\":\"$TRACTEUR1_ID\",\"creneauDebut\":\"${DEMAIN}T06:00:00Z\",\"creneauFin\":\"${DEMAIN}T12:00:00Z\"}]")
exiger "$TOURNEE1_ID" "planification tournée 1"
exiger "$TOURNEE2_ID" "planification tournée 2"
echo "  tournée 1 (vers TERMINEE) = $TOURNEE1_ID ; tournée 2 (vers ANNULEE) = $TOURNEE2_ID"

echo "  démarrage tournée 1 (chef.equipe) -> EN_COURS : $(patch "$BASE_URL/api/tournees/$TOURNEE1_ID/demarrer" "$CHEF_TOKEN")"

echo "  2 réceptions pressoir (responsable.pressoir) sur la tournée 1"
creer_reception() {
    poids="$1"; qualite="$2"
    $CURL -X POST "$BASE_URL/api/pressoirs/$PRESSOIR_ID/receptions" -H "Authorization: Bearer $PRESSOIR_TOKEN" \
        -H "Content-Type: application/json" \
        -d "{\"tourneeId\":\"$TOURNEE1_ID\",\"benneRessourceId\":\"$BENNE1_ID\",\"poids\":$poids,\"qualite\":\"$qualite\"}" \
        -o /dev/null -w "%{http_code}"
}
echo "    réception 1 (200kg EXTRA): $(creer_reception 200 EXTRA)"
echo "    réception 2 (150kg COURANTE): $(creer_reception 150 COURANTE)"

echo "  avancement puis fin de tournée 1 (chef.equipe) -> TERMINEE, récolte B -> TERMINEE"
echo "    avancement: $(patch "$BASE_URL/api/tournees/$TOURNEE1_ID/avancement" "$CHEF_TOKEN" "{\"avancement\":0.6,\"quantites\":[{\"recolteId\":\"$R_B\",\"quantiteRecoltee\":400}]}")"
echo "    terminer: $(patch "$BASE_URL/api/tournees/$TOURNEE1_ID/terminer" "$CHEF_TOKEN" "{\"quantites\":[{\"recolteId\":\"$R_B\",\"quantiteRecoltee\":780}]}")"

echo "  annulation tournée 2 (responsable.collecte) -> ANNULEE, récolte D revient à VALIDEE : $(patch "$BASE_URL/api/tournees/$TOURNEE2_ID/annuler" "$COLLECTE_TOKEN")"

echo ""
echo "=== 8/9 — alertes (4 types, traitées à 3 statuts différents + 1 laissée nouvelle) ==="
creer_alerte() {
    token="$1"; vergerId="$2"; type="$3"; description="$4"; lon="$5"; lat="$6"
    $CURL -X POST "$BASE_URL/api/alertes" -H "Authorization: Bearer $token" \
        -H "Content-Type: application/json" \
        -d "{\"vergerId\":\"$vergerId\",\"type\":\"$type\",\"description\":\"$description\",\"geolocalisation\":{\"longitude\":$lon,\"latitude\":$lat}}" \
        | extraire_id
}
ALERTE1_ID=$(creer_alerte "$AGRI1_TOKEN" "$ALIBEY_ID" MATURITE_OPTIMALE "Olives a maturite optimale, pretes pour recolte" 10.76 34.74)
ALERTE2_ID=$(creer_alerte "$AGRI2_TOKEN" "$AMMOUNA_ID" PLUIE "Fortes pluies annoncees, risque pour la recolte" 10.72 34.72)
ALERTE3_ID=$(creer_alerte "$AGRI1_TOKEN" "$SIOUD_ID" RAVAGEUR "Presence de mouche de l'olive observee" 10.70 34.70)
ALERTE4_ID=$(creer_alerte "$AGRI2_TOKEN" "$AMMOUNA_ID" AUTRE "Cloture endommagee cote nord" 10.72 34.72)
exiger "$ALERTE1_ID" "création alerte maturité (alibey)"
exiger "$ALERTE3_ID" "création alerte ravageur (verger sioud)"
exiger "$ALERTE4_ID" "création alerte autre (vergerammouna)"
echo "  alerte1(MATURITE_OPTIMALE)=$ALERTE1_ID alerte2(PLUIE)=$ALERTE2_ID alerte3(RAVAGEUR)=$ALERTE3_ID alerte4(AUTRE)=$ALERTE4_ID"

echo "  traitement alerte1 : valider la récolte A trouvée en attente, puis marquer TRAITEE"
RECOLTES_EN_ATTENTE=$($CURL "$BASE_URL/api/alertes/$ALERTE1_ID/recoltes-en-attente" -H "Authorization: Bearer $COLLECTE_TOKEN")
echo "    récoltes en attente pour cette alerte : $RECOLTES_EN_ATTENTE"
echo "    valider R_A: $(patch "$BASE_URL/api/recoltes/$R_A/valider" "$COLLECTE_TOKEN")  traiter alerte1: $(patch "$BASE_URL/api/alertes/$ALERTE1_ID/traiter" "$COLLECTE_TOKEN" '{"statut":"TRAITEE"}')"

echo "  alerte3 -> EN_COURS_TRAITEMENT ; alerte4 -> IGNOREE ; alerte2 laissée NOUVELLE"
echo "    alerte3: $(patch "$BASE_URL/api/alertes/$ALERTE3_ID/traiter" "$COLLECTE_TOKEN" '{"statut":"EN_COURS_TRAITEMENT"}')  alerte4: $(patch "$BASE_URL/api/alertes/$ALERTE4_ID/traiter" "$COLLECTE_TOKEN" '{"statut":"IGNOREE"}')"

echo ""
echo "=== 9/9 — terminé ==="
echo "Voir le tableau des comptes de test dans la réponse de Claude / scripts/seed-test-complet.sh."
