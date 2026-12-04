# Déploiement Render — `render.yaml`

Référence pour `render.yaml` (racine du repo) : architecture, variables d'environnement,
et ce qui reste à saisir manuellement sur le Dashboard Render avant un premier déploiement
sain. Voir aussi `docs/deployment/12-facteurs.md` (conformité 12 facteurs) et
`docs/deployment/sauvegarde-restauration.md` (sauvegarde Atlas).

## Architecture

Deux services web Docker (`oliveconnect-backend`, `oliveconnect-frontend`), plan `free`,
région `frankfurt`. Le frontend (nginx) reverse-proxy `/api/*` vers l'URL **publique**
HTTPS du backend (pas le réseau privé Render, qui exige un plan payant côté service
recevant le trafic — voir `docs/deployment/12-facteurs.md`) ; chaque service résout l'URL
de l'autre via `RENDER_EXTERNAL_URL` (`fromService`/`envVarKey`), jamais un sous-domaine
`onrender.com` deviné ou codé en dur.

`autoDeployTrigger: off` sur les deux services : pas de déploiement automatique tant que
le pipeline CI (sous-sprint 6) ne peut pas conditionner un déploiement au succès des tests
(`autoDeployTrigger: checksPass` sera alors le réglage naturel).

## Variables d'environnement du backend (`oliveconnect-backend`)

| Variable | Origine dans render.yaml | Rôle |
|---|---|---|
| `PORT` | injectée automatiquement par Render | port d'écoute HTTP (`server.port`, cf. 12-facteurs.md) |
| `SPRING_PROFILES_ACTIVE` | `value: prod` | active `ProductionSafetyConfig` (refuse de démarrer si `JWT_SECRET` est invalide) |
| `MONGODB_URI` | `sync: false` → **à saisir sur le Dashboard** | connexion MongoDB Atlas (sous-sprint 4) |
| `JWT_SECRET` | `generateValue: true` | généré par Render, jamais la valeur de dev par défaut |
| `OLIVECONNECT_ADMIN_EMAIL` | `sync: false` → **à saisir sur le Dashboard** | email du compte administrateur initial (`DataSeedingConfig`) |
| `OLIVECONNECT_ADMIN_MOTDEPASSE` | `sync: false` → **à saisir sur le Dashboard** | mot de passe du compte administrateur initial |
| `SPRINGDOC_SWAGGER_UI_ENABLED` | `value: "false"` | désactive Swagger UI en production |
| `CORS_ALLOWED_ORIGINS` | `fromService` → URL publique du frontend | origines autorisées (CORS) |

Variables lues par `application.yml` qui gardent leur valeur par défaut en production (pas
besoin de les définir dans render.yaml, sauf pour s'en écarter délibérément) :
`JWT_EXPIRATION_MS`, `IMPORT_DATA_DIR`, `IMPORT_CRON`, `STATS_CRON`, `MATURITE_SEUIL_OPTIMAL`.

## Variables d'environnement du frontend (`oliveconnect-frontend`)

| Variable | Origine dans render.yaml | Rôle |
|---|---|---|
| `PORT` | injectée automatiquement par Render | port d'écoute nginx (`frontend/nginx/default.conf.template`) |
| `BACKEND_ORIGIN` | `fromService` → URL publique du backend | cible du reverse proxy `/api/*` |

## À saisir manuellement sur le Dashboard Render (checklist)

Les variables `sync: false` ci-dessus sont demandées par Render au moment de l'approbation
du Blueprint (ou éditables ensuite sur la page **Environment** du service) — Render ne les
resynchronise jamais depuis `render.yaml` après la première saisie :

1. **`MONGODB_URI`** (service `oliveconnect-backend`) — chaîne de connexion Atlas
   (`mongodb+srv://...`), une fois le cluster créé (sous-sprint 4, géré par l'utilisateur).
   Tant que cette valeur n'est pas renseignée, le déploiement reste en échec de health check.
2. **`OLIVECONNECT_ADMIN_EMAIL`** (service `oliveconnect-backend`) — email du compte
   administrateur de production (ne pas réutiliser l'email de dev `admin@oliveconnect.tn`).
3. **`OLIVECONNECT_ADMIN_MOTDEPASSE`** (service `oliveconnect-backend`) — mot de passe du
   compte administrateur de production (ne pas réutiliser le mot de passe de dev).

Egalement requis, hors Render (voir `docs/deployment/sauvegarde-restauration.md`) :

4. **Secret GitHub `MONGODB_URI`** (repo → Settings → Secrets and variables → Actions) —
   utilisé par `.github/workflows/mongodb-backup.yml`, idéalement un utilisateur Atlas en
   lecture seule, distinct de celui utilisé par le backend.
