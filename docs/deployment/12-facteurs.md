# OliveConnect — conformité aux 12 facteurs (cloud-native)

Sous-sprint 1 du déploiement Render/MongoDB Atlas (`docs/deployment/sprint.md`). Objectif :
auditer le backend Spring Boot et le frontend Angular facteur par facteur, et corriger les
points bloquants avant la conteneurisation (sous-sprints 2-3).

## I. Base de code

Un seul dépôt (`github.com/sdmoun/oliveconnect`), un seul code déployé en plusieurs
instances (local / Render). Conforme, aucune action.

## II. Dépendances

`pom.xml` (Maven) et `package.json` (npm) déclarent explicitement toutes les
dépendances ; aucune dépendance système implicite (pas d'appel à un binaire externe
non packagé). Conforme.

## III. Config

Toute la configuration qui varie entre environnements est déjà lue depuis des
variables d'environnement, avec une valeur par défaut adaptée au développement local
(`backend/src/main/resources/application.yml`) :

| Variable | Rôle | Défaut dev |
|---|---|---|
| `MONGODB_URI` | connexion MongoDB (Atlas en prod) | `mongodb://localhost:27017/...?replicaSet=rs0` |
| `JWT_SECRET` / `JWT_EXPIRATION_MS` | signature des jetons | secret de dev explicite |
| `IMPORT_DATA_DIR` / `IMPORT_CRON` | import de données externes | `./data-import`, horaire |
| `STATS_CRON` | recalcul du tableau de bord | toutes les 30 min |
| `MATURITE_SEUIL_OPTIMAL` | règle métier verger | `0.8` |
| **`PORT`** *(ajouté ici)* | port d'écoute HTTP | `8083` |
| **`CORS_ALLOWED_ORIGINS`** *(ajouté ici)* | origines autorisées (CORS) | `http://localhost:*` |

Deux trous corrigés dans ce sous-sprint :
- **Port fixe** (`server.port: 8083` en dur) : Render assigne et injecte son propre
  port via la variable `PORT`, qu'un service doit écouter sous peine d'échec du health
  check. Remplacé par `server.port: ${PORT:8083}`.
- **CORS codé en dur** (`SecurityConfig.corsConfigurationSource()` n'autorisait que
  `http://localhost:*`) : en déploiement, le frontend est servi depuis un domaine Render
  distinct du backend (deux conteneurs). Externalisé en
  `oliveconnect.security.cors-allowed-origins`, injecté au constructeur de
  `SecurityConfig` (même motif que `VergerService.seuilMaturiteOptimale`).

Le frontend (`frontend/src/environments/`) suit déjà ce principe via les deux fichiers
d'environnement Angular : `environment.ts` (prod, `apiUrl: '/api'`, relatif — adapté à un
reverse proxy même-origine) et `environment.development.ts` (dev,
`http://localhost:8083/api`), sélectionnés par `fileReplacements` dans `angular.json`.
Rien à changer côté frontend.

## IV. Services externes (backing services)

MongoDB est déjà traité comme une ressource attachée, interchangeable via `MONGODB_URI`
sans changement de code (local → Atlas = juste changer la variable). Conforme.

## V. Build, release, run

`mvn package` (backend) / `ng build` (frontend) produisent un artefact immuable ;
l'exécution ne lit que des variables d'environnement, jamais de fichier modifié après
coup. Conforme ; formalisé par les Dockerfiles des sous-sprints 2-3.

## VI. Processus

Le backend est sans état entre requêtes : JWT (pas de session serveur,
`SessionCreationPolicy.STATELESS` dans `SecurityConfig`), et le seul état mémoire
process-local (`DonneeExterneImportService.journalParFichier`, le dernier journal
d'import affiché à l'écran admin) est un cache d'affichage reconstruit à chaque import,
pas une donnée métier : sa perte au redémarrage n'a pas de conséquence. Conforme.

## VII. Export de ports

Le service s'auto-héberge (serveur HTTP embarqué Tomcat de Spring Boot) et expose son
port via `server.port` (désormais piloté par `PORT`, cf. facteur III). Conforme.

## VIII. Concurrence

Mise à l'échelle par ajout d'instances du même process (stateless, cf. facteur VI) ;
le job planifié (`@Scheduled`) est idempotent (import par clé naturelle, recalcul de
vue matérialisée) donc sans risque en cas de double exécution. Pas de changement requis
pour ce sous-sprint.

## IX. Jetabilité (disposability)

Démarrage rapide (pas d'état à reconstruire), arrêt propre géré par Spring Boot
(fermeture du pool de connexions Mongo, drain des requêtes en cours). Conforme.

## X. Parité dev/prod

Même image/mêmes dépendances du local à la prod (Docker, sous-sprints 2-3) ; seule la
donnée externe change (MongoDB local vs Atlas), via `MONGODB_URI`. Conforme après ce
sous-sprint (le port et le CORS ne dépendaient plus que de variables, plus de branche
de code différente entre environnements).

## XI. Logs

Spring Boot écrit déjà sur la sortie standard (pas de fichier de log applicatif
configuré) — c'est à la plateforme d'hébergement (Render) de collecter ce flux.
Conforme, aucune action.

## XII. Processus d'administration

`POST /api/statistiques/recalculer` (ADMINISTRATEUR) permet de rejouer le recalcul du
tableau de bord à la demande, dans le même environnement que l'application (pas de
script ad hoc séparé). Conforme.

## Observabilité ajoutée dans ce sous-sprint : health check

`/actuator/health` était déjà autorisé dans `SecurityConfig` (`permitAll`) mais
`spring-boot-starter-actuator` n'était pas une dépendance du projet : l'endpoint
renvoyait 404. Ajouté au `pom.xml`, avec `management.endpoints.web.exposure.include:
health` — nécessaire pour que Render (ou tout orchestrateur) puisse vérifier que le
service est prêt à recevoir du trafic.
