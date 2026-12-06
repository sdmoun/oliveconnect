# OliveConnect — Rapport d'avancement et guide de reprise

Ce document explique **tout ce qui a été construit jusqu'ici**, **pourquoi**
ces choix ont été faits, et **ce qu'il reste à faire** pour finaliser le
projet et le rapport. Il est pensé pour que vous puissiez reprendre le
travail seul, module par module.

Périmètre retenu (4 fonctionnalités sur 5) : collectes/vergers + carte
interactive, alertes terrain, gestion des ressources (+ tournées), tableau
de bord des performances.

---

## 1. Vue d'ensemble de l'arborescence

```
olive_project/
├── docs/
│   └── conception/
│       ├── 01-diagramme-classes.md      → diagramme UML (Mermaid)
│       ├── 02-schema-nosql.md           → schéma MongoDB détaillé
│       ├── 03-regles-transformation.md  → UML → NoSQL, règle par règle
│       └── 04-api-persistance.md        → justification MongoDB + Spring Data
├── backend/        → API Spring Boot (Java 21, Maven)
└── frontend/       → Application Angular 22 (standalone, signals)
```

Commencez toujours par relire `docs/conception/` : c'est le plan directeur,
tout le code backend est une traduction directe de ces 4 documents.

---

## 2. Conception (docs/conception/)

### 2.1 Diagramme de classes (`01-diagramme-classes.md`)

Décrit en Mermaid toutes les classes métier : `Utilisateur` (+ 6 rôles),
`Verger`/`Parcelle`/`VarieteOlive`, `AlerteVerger`, `Recolte`, `Tournee` +
`AffectationRessource` (classe-association avec `Ressource`), `Pressoir` +
`ReceptionPressoir`, `Notification`, les flux externes simulés
(`DonneeMeteo`, `DonneeCapteurMaturite`) et la vue `StatistiqueAgregee` du
tableau de bord.

### 2.2 Schéma NoSQL (`02-schema-nosql.md`)

13 collections MongoDB avec, pour chacune : le document JSON exact, les
champs embarqués vs référencés, les index (y compris géospatiaux `2dsphere`
et TTL), et une réflexion sur le sharding (non activé vu le volume, mais
justifié au cas où).

### 2.3 Règles de transformation (`03-regles-transformation.md`)

10 règles numérotées (R1 à R10) qui expliquent *pourquoi* chaque choix de
schéma a été fait (héritage → discriminant, composition bornée → embarqué,
forte volumétrie → time series, etc.), avec un tableau récapitulatif
UML → MongoDB. **C'est la pièce la plus utile pour la partie "conception"
de votre rapport final.**

### 2.4 Justification de l'API de persistance (`04-api-persistance.md`)

Comparatif MongoDB vs Elasticsearch/Cassandra/Redis, et pourquoi Spring Data
MongoDB (repositories + `MongoTemplate`/`Aggregation`) a été retenu plutôt
que du SQL ou un ODM alternatif.

**À faire pour le rapport** : reprendre ces 4 fichiers quasiment tels quels
dans les sections correspondantes de votre rapport (ils sont déjà rédigés
en français académique).

---

## 3. Backend — `backend/` (Spring Boot 3.3.5, Java 21, MongoDB)

### 3.1 Organisation : un package par domaine métier

Chaque module suit strictement la même structure en 4 couches imposée par
le cahier des charges : **Controller → Service → Repository → Entity**.

| Package | Rôle | Fichiers clés |
|---|---|---|
| `common` | enums partagés, exceptions, `GlobalExceptionHandler` | `common/enums/*.java`, `common/exception/*.java` |
| `config` | configuration transverse | `MongoConfig` (auditing), `OpenApiConfig` (Swagger), `DataSeedingConfig` (admin par défaut) |
| `security` | authentification JWT | `SecurityConfig`, `JwtService`, `JwtAuthenticationFilter`, `CustomUserDetails(Service)`, `AuthController` |
| `utilisateur` | comptes + rôles | `Utilisateur` (collection unique + discriminant `role`), `ProfilUtilisateur` (champs par rôle) |
| `verger` | vergers + parcelles | `Verger`, index `2dsphere` sur `localisation` ; `Parcelle` en collection séparée (`vergerId`, index `{vergerId: 1}`) |
| `variete` | référentiel variétés d'olive | simple CRUD |
| `alerte` | signalements terrain | `AlerteVerger` référence `Verger` + copie un `VergerSnapshot` (dénormalisation) |
| `recolte` | déclarations de récolte | cycle de statuts complet (voir §3.3) |
| `ressource` | ouvriers/tracteurs/bennes/matériel | collection unique + discriminant `type`, `disponibilites` embarquées |
| `tournee` | tournées de collecte | orchestre `recolte` + `ressource`, `AffectationRessource` embarquée |
| `pressoir` | pressoirs + réceptions + charges du jour | capacité journalière : `$inc` conditionnel atomique sur `chargesPressoir` via `MongoTemplate` |
| `notification` | notifications utilisateur | index TTL (purge auto à 90 jours) |
| `donneeexterne` | météo + capteurs de maturité | **collections time series** MongoDB + job d'import planifié |
| `statistique` | tableau de bord | vue matérialisée recalculée par pipeline d'agrégation `$lookup`/`$group` |

### 3.2 Sécurité

- JWT stateless (`io.jsonwebtoken`), filtre `JwtAuthenticationFilter` placé
  avant `UsernamePasswordAuthenticationFilter`.
- Chaque endpoint sensible porte un `@PreAuthorize("hasRole(...)")` ou
  `hasAnyRole(...)` correspondant exactement aux acteurs du cahier des
  charges (section I.4).
- Un compte administrateur est **créé automatiquement** au premier
  démarrage sur une base vide (`DataSeedingConfig`) :
  - email : `admin@oliveconnect.tn`
  - mot de passe : `AdminOlive2026!`
  - personnalisable via `oliveconnect.admin.email` / `oliveconnect.admin.mot-de-passe`.
- Un agriculteur peut s'inscrire librement (`POST /api/auth/inscription`).
  Tous les autres rôles (responsable de collecte, chef d'équipe,
  responsable logistique, responsable pressoir) doivent être créés par un
  administrateur via `POST /api/utilisateurs`.

  **⚠️ Point important non terminé** : il n'y a **pas encore d'écran
  frontend** pour qu'un administrateur crée ces comptes. Pour tester les
  autres rôles aujourd'hui, il faut appeler l'API directement (via
  Swagger UI sur `/swagger-ui.html`, ou Postman) avec le token admin.
  C'est la prochaine chose à construire côté frontend (un écran
  "Gestion des comptes" réservé à `ADMINISTRATEUR`).

### 3.3 Workflows métier à connaître (logique dans les Services)

- **Récolte** : `DEMANDEE` (agriculteur déclare) → `VALIDEE` (responsable
  de collecte) → `PLANIFIEE` (affectée à une tournée) → `EN_COURS` →
  `TERMINEE`, ou `ANNULEE` tant qu'elle n'est pas démarrée.
- **Tournée** (`TourneeService.planifier`) : en une opération, elle affecte
  des récoltes `VALIDEE` (→ `PLANIFIEE`) et réserve des ressources
  `DISPONIBLE` (→ `AFFECTE`), puis envoie une `Notification` à chaque
  agriculteur concerné. `demarrer()` bascule aussi les récoltes liées en
  `EN_COURS`. `terminer()`/`annuler()` libèrent les ressources.
- **Responsable logistique** (« Ressources ») : inventaire filtrable par
  type (ouvriers saisonniers, tracteurs, bennes, matériel), attributs propres
  à chaque type (capacité d'une benne, immatriculation, nature et quantité du
  matériel), état modifiable en un clic (en marche / maintenance / hors
  service) avec avertissement et notification des tournées à venir
  concernées, et calendrier hebdomadaire ressources × jours.
- **Chef d'équipe** (« Mes tournées ») : démarre sa tournée le jour prévu,
  enregistre l'avancement et les quantités au fil de l'eau, signale l'état de
  chaque verger (`EN_COURS_RECOLTE` / `PROBLEME_SIGNALE`, route limitée à sa
  tournée en cours), puis clôture après confirmation. Une tournée `TERMINEE`
  est verrouillée : toute modification est refusée (409).
- **Pressoir** : la capacité est journalière (`capaciteJournaliere`).
  `reserverCapacite` incrémente le compteur du jour (`chargesPressoir`, un
  document par pressoir et par jour, motif Computed) par un `updateOne` dont le
  filtre contient la condition de capacité : contrôle et incrément atomiques,
  erreur métier (409) si la benne dépasse la capacité restante du jour. Une
  benne n'est pesée qu'une fois par tournée.
- **Responsable du pressoir** (« Réceptions pressoir ») : pèse les bennes
  (poids, qualité) et **communique sa capacité de traitement** sur un planning
  de 7 jours : capacité réduite ou fermeture pour un jour, avec motif
  (`PUT /api/pressoirs/{id}/capacites/{jour}`). L'annonce est rangée dans le
  document du jour de `chargesPressoir`, lue par le contrôle atomique des
  réceptions, et notifiée aux responsables de collecte (`CAPACITE_PRESSOIR`) ;
  une alerte `PRESSOIR_PRESQUE_PLEIN` part quand la charge du jour franchit
  85 %. L'écran de planification des tournées affiche la place des pressoirs
  le jour choisi. **Chaque pressoir a son propre compte, et un seul** (409
  sinon, index unique partiel `un_compte_par_pressoir`) ; la référence
  pressoir ↔ compte est tenue des deux côtés.
- **Tableau de bord** (`StatistiqueAggregationService`) : tourne toutes les
  30 min par défaut (`oliveconnect.statistiques.cron`), exécute deux
  pipelines d'agrégation MongoDB réels (`$lookup` + `$group`) sur
  `recoltes`/`vergers`/`tournees` et sur `receptionsPressoir`/`ressources`,
  puis upsert les résultats dans `statistiquesAgregees`. Le frontend ne
  lit **jamais** les collections brutes pour le dashboard — uniquement
  cette vue précalculée (conforme à la règle R7 de la conception).
  La vue est **polymorphe** (`type` VERGER / GLOBAL / PRESSOIR), calculée
  par deux agrégations `$facet`, rattrapée pour tous les mois au démarrage.
  L'écran montre : chiffre phare (kg récoltés, ou kg reçus pour le
  responsable du pressoir), tuiles avec écart au mois précédent, évolution
  sur 6 mois (colonnes groupées + infobulle + tableau des valeurs), qualité
  (barre segmentée), charge des pressoirs (jauges) et classement des
  vergers ; le responsable du pressoir ne voit que son pressoir.
  Palette des graphiques validée (daltonisme, contraste) en clair et en sombre.
- **Import de données externes** (III.2, deux sources simulées) : job
  planifié (`oliveconnect.import.cron`, toutes les heures par défaut) qui
  lit, dans `backend/data-import/` :
  - un **référentiel** (`varietes.json`, `pressoirs.json`,
    `ressources.json` — 3 variétés, 2 pressoirs autour de Sfax, une
    dizaine de ressources) importé de façon **idempotente** par clé
    naturelle (nom de variété/pressoir, libellé de ressource) : un
    élément déjà présent est mis à jour, jamais dupliqué ;
  - une **donnée dynamique** (`capacite-pressoirs.json`) qui met à jour la
    capacité journalière d'un pressoir déjà référencé (ex. maintenance) ;
  - les flux déjà en place (`meteo.json`, `capteurs-maturite.json`).

  Chaque élément est contrôlé (champs obligatoires, valeurs positives,
  énumérations connues, coordonnées GeoJSON valides) ; un élément non
  conforme est rejeté et journalisé avec sa raison, sans bloquer les
  autres. Le journal (`ResultatImport`) donne à chaque import le nombre
  d'éléments créés/mis à jour/rejetés. Fichiers météo/capteurs d'exemple
  déjà présents — **remplacez les `vergerId` placeholders par de vrais
  IDs** une fois des vergers créés pour voir ces deux imports fonctionner
  (les référentiels, eux, fonctionnent dès le premier démarrage).

### 3.4 Lancer le backend

```bash
cd backend
mvn spring-boot:run
```

Prérequis : MongoDB sur `mongodb://localhost:27017` (ou variable
d'environnement `MONGODB_URI`).

- Port par défaut : **8083** (changé depuis 8080 car un service Oracle
  TNS Listener occupait déjà ce port sur cette machine — changez-le dans
  `backend/src/main/resources/application.yml` si besoin sur une autre
  machine).
- Swagger UI : `http://localhost:8083/swagger-ui.html`
- Tests : `mvn test` (démarre une instance MongoDB embarquée via
  Flapdoodle, aucune base externe nécessaire).

### 3.5 Build vérifié

`mvn compile` et `mvn test` passent tous les deux (`BUILD SUCCESS`). Le
test de contexte (`OliveConnectApiApplicationTests`) charge tout
l'écosystème Spring (sécurité, 13 repositories Mongo, jobs planifiés) sans
erreur.

---

## 4. Frontend — `frontend/` (Angular 22, standalone components, signals)

### 4.1 Organisation

```
src/app/
├── core/
│   ├── models/        → interfaces TypeScript miroir des DTO backend
│   ├── aide/          → fiches-aide.ts : contenu de l'aide en ligne et étapes de la visite guidée
│   ├── services/      → un service HTTP par domaine (VergerService, AlerteService, ...) + AideService
│   ├── guards/         → authGuard, roleGuard([...]) fonctionnels
│   └── interceptors/   → jwtInterceptor (ajoute le Bearer token, gère le 401)
├── layout/
│   ├── barre-laterale/     → menu adapté au rôle connecté
│   ├── notifications-menu/ → cloche de notifications (compteur non-lues)
│   ├── aide-panneau/       → panneau d'aide contextuelle (bouton « ? »)
│   └── visite-guidee/      → visite guidée des nouveaux utilisateurs
└── features/
    ├── aide/{centre-aide}
    ├── auth/{login,inscription}
    ├── vergers/{carte-vergers,liste-vergers,nouveau-verger}
    ├── alertes/{signaler-alerte,liste-alertes}
    ├── recoltes/{declarer-recolte,mes-recoltes,validation-recoltes}
    ├── ressources/{liste-ressources}
    ├── tournees/{planifier-tournee,mes-tournees}
    ├── pressoir/{receptions-pressoir}
    └── dashboard/{tableau-de-bord}
```

Convention Angular 22 : **pas de suffixe `.component`**, un composant =
`nom.ts` + `nom.html` + `nom.scss`, standalone (`imports: [...]` directement
dans `@Component`), state géré avec des `signal()`.

### 4.2 Comment le routage/sécurité s'articulent

`app.routes.ts` déclare chaque route avec `canActivate: [roleGuard([...])]`.
**Ces listes de rôles doivent rester synchronisées avec les
`@PreAuthorize` du backend** — un oubli de synchronisation a déjà été
trouvé et corrigé pendant les tests (voir §6.2). Si vous ajoutez un
endpoint ou changez un rôle autorisé côté backend, répercutez-le dans
`app.routes.ts`.

### 4.3 Carte interactive

`features/vergers/carte-vergers` utilise **Leaflet** (`npm install
leaflet @types/leaflet`, déjà fait) avec des `circleMarker` colorés par
`StatutVerger` (pas d'icônes images, donc pas de souci de chemin d'assets
Leaflet classique). Fond de carte OpenStreetMap, centré sur Sfax. Accessible
sans connexion (`/carte`, correspond au rôle **Visiteur** du cahier des
charges).

### 4.4 Lancer le frontend

```bash
cd frontend
npm install   # déjà fait, mais au cas où
ng serve
```

Ouvrir `http://localhost:4200`. `src/environments/environment.development.ts`
pointe déjà vers `http://localhost:8083/api`.

### 4.5 Build vérifié

`ng build` passe (`Application bundle generation complete`), seul
avertissement : Leaflet est en CommonJS (normal, sans impact en mode non-SSR).

### 4.6 Aide en ligne (exigence de qualité III.1)

Le sujet demande une « aide en ligne permanente : pages d'aide contextuelles
et visite guidée proposée aux nouveaux utilisateurs ». Trois éléments y
répondent :

- **Aide contextuelle** : un bouton **« ? »** dans la barre du haut (et dans
  l'en-tête public des visiteurs) ouvre un panneau avec la fiche d'aide de
  **l'écran courant**, adaptée au **rôle** (ex. sur la carte, le visiteur et
  le responsable de collecte n'ont pas la même aide). Le bouton est présent
  sur tous les écrans, d'où le caractère « permanent ».
- **Page `/aide`** (publique, comme la carte) : toutes les fiches utiles au
  rôle connecté, avec une recherche tolérante aux accents (« tournee »
  trouve « Tournée »), et un lien vers chaque écran décrit.
- **Visite guidée** : à la connexion, un nouvel utilisateur se voit proposer
  « Commencer la visite / Plus tard / Non merci ». Chaque étape met en
  surbrillance un élément de l'interface (liens du menu marqués
  `data-visite`, cloche, bouton d'aide) avec une bulle Précédent / Suivant /
  Passer ; les étapes dépendent du rôle (7 pour un agriculteur). Sur
  téléphone, le menu s'ouvre de lui-même. Relançable depuis le panneau
  d'aide. Écrite sans bibliothèque (signals + un cadre en position fixe dont
  l'ombre assombrit le reste de l'écran).

**Choix de conception.**
- Le **contenu** des fiches est statique, dans
  `core/aide/fiches-aide.ts` : il change avec les écrans, pas avec les
  données, il n'a donc pas sa place en base. Pour modifier un texte d'aide,
  c'est ce seul fichier.
- Savoir si un utilisateur est **« nouveau »** est en revanche un état du
  **compte** : champ `Utilisateur.visiteGuideeVue` (booléen), renvoyé par
  `POST /api/auth/login` et passé à `true` par
  `PATCH /api/utilisateurs/moi/visite-guidee` (visite terminée, passée ou
  refusée). Stocké en base plutôt que dans le navigateur pour que la visite
  ne soit proposée qu'une fois, même en passant du téléphone au PC.
  **Imbriqué** dans le document utilisateur (lu avec lui à chaque
  connexion) et **sans index** (règle R11 : aucune requête ne filtre
  dessus). Un ancien document sans la clé se lit `false` : la visite est
  proposée une fois aux comptes existants. Répercuté dans
  `01-diagramme-classes.md`, `02-schema-nosql.md` et `04-api-persistance.md`.
- « Plus tard » ne touche pas la base : la visite est reproposée à la
  session suivante du navigateur (`sessionStorage`, par utilisateur).

**Tests.** `VisiteGuideeTest` (backend) : un nouveau compte reçoit
`visiteGuideeVue = false` à la connexion, le passe à « vu », reçoit `true`
à la connexion suivante ; la route exige une connexion (401 sinon).
Vérifié aussi à l'écran, sur ordinateur (1440 px) et téléphone (360 et
390 px).

**Après un `git pull`** : redémarrer le backend, sinon la connexion ne
renvoie pas `visiteGuideeVue` et la visite n'est jamais proposée.

---

## 5. Test en conditions réelles (déjà fait)

Les deux apps ont été lancées ensemble contre une **vraie instance MongoDB**
(service Windows déjà installé sur la machine, pas une base de test) et
testées au clavier/souris dans Chrome :

1. `/carte` s'affiche publiquement, sans connexion.
2. Connexion avec le compte admin seedé → JWT stocké → navbar affiche bien
   tous les liens réservés à `ADMINISTRATEUR`.
3. Tableau de bord affiche correctement "Aucune statistique disponible"
   (base vide) plutôt que de planter.
4. Création d'une ressource (`BENNE`, "Benne 1") via le formulaire → bien
   persistée en base → réapparaît dans la liste après rechargement.
5. Aucune erreur dans la console du navigateur.

### 5.1 Bugs trouvés et corrigés pendant ce test

| Bug | Cause | Correction |
|---|---|---|
| `GET /api/utilisateurs` interdit à `RESPONSABLE_COLLECTE` | Annotation trop restrictive (`ADMINISTRATEUR` seul) alors que le frontend en a besoin pour lister les chefs d'équipe lors de la planification d'une tournée | `UtilisateurController.findAll` autorise maintenant aussi `RESPONSABLE_COLLECTE` et `RESPONSABLE_LOGISTIQUE` |
| `GET /api/tournees/mes-tournees` → 403 pour un admin | Backend limitait à `hasRole('CHEF_EQUIPE')` alors que le frontend autorisait aussi `ADMINISTRATEUR` sur cette route | Backend autorise maintenant `hasAnyRole('CHEF_EQUIPE','ADMINISTRATEUR')` |
| Erreurs de compilation Angular : `Property 'fb' is used before its initialization` | Piège classique TypeScript : un champ `readonly form = this.fb.group(...)` initialisé *avant* qu'un paramètre de constructeur (`private readonly fb: FormBuilder`) ne soit assigné | Remplacé par `private readonly fb = inject(FormBuilder);` déclaré en premier champ de la classe (ordre d'initialisation des champs, pas du constructeur) — appliqué à 8 composants |
| `NG8004: No pipe found with name 'date'/'number'` | Composants standalone n'important pas `CommonModule` alors que leurs templates utilisent `| date` / `| number` | Ajout de `CommonModule` aux `imports` de 8 composants |
| Port 8080 déjà utilisé | Service Oracle TNS Listener préexistant sur la machine | Port par défaut changé à 8083 dans `application.yml` + `environment.development.ts` |

Ces corrections sont déjà appliquées dans le code actuel — vous n'avez rien
à refaire, c'est juste pour comprendre l'historique si vous retrouvez ces
messages d'erreur ailleurs.

---

## 6. Ce qu'il reste à faire

### 6.1 Fonctionnel (frontend)

- **Écran de gestion des comptes** (admin uniquement) : créer/lister les
  responsables de collecte, chefs d'équipe, responsables logistique et
  pressoir. Backend déjà prêt (`POST/GET /api/utilisateurs`), juste le
  frontend manque.
- **Formulaire d'ajout de parcelles** à un verger existant (aujourd'hui,
  les parcelles ne peuvent être saisies qu'à la création du verger).
- **Upload de photos** pour les alertes terrain : mentionné dans le
  diagramme de conception comme champ optionnel, mais **pas implémenté**
  ni côté entité `AlerteVerger`, ni côté formulaire. À ajouter si vous
  voulez respecter 100% le diagramme de conception (sinon, retirez la
  mention du rapport ou documentez-le comme simplification volontaire).
- **Carte interactive enrichie** : filtrer par statut, afficher les
  alertes sur la carte (actuellement seuls les vergers y sont affichés).

### 6.2 Qualité / tests

- Un seul test backend existe (`OliveConnectApiApplicationTests`, test de
  démarrage). Le cahier des charges demande des scénarios nominaux et
  alternatifs par cas d'utilisation — à ajouter avec JUnit + éventuellement
  `@DataMongoTest` par Service (ex. tester qu'on ne peut pas valider une
  récolte déjà validée, qu'une ressource indisponible ne peut pas être
  réservée, etc.).
- Aucun test frontend (Vitest est configuré par défaut par Angular CLI
  mais aucun test métier écrit).

### 6.3 Déploiement (section V du cahier des charges — pas commencé)

- Choisir et configurer un serveur web (Apache/Nginx/IIS) pour servir le
  build Angular (`ng build` → dossier `dist/frontend`) et reverse-proxyer
  vers l'API Spring Boot.
- Documenter la procédure de déploiement, la sauvegarde MongoDB
  (`mongodump`/`mongorestore` planifiés), et la supervision (logs, taux de
  disponibilité, consommation ressources) — exigé explicitement par le
  sujet.
- Gestion des utilisateurs/droits en production (ne pas utiliser le mot de
  passe admin par défaut tel quel — le changer via variables
  d'environnement `oliveconnect.admin.*`).

### 6.4 Rapport écrit

Utilisez directement `docs/conception/*.md` pour les sections conception/
schéma NoSQL/règles de transformation/justification API. Il manque encore,
à rédiger vous-même :
- Étude préalable et analyse des besoins (contexte, acteurs — vous pouvez
  partir de l'énoncé et l'enrichir).
- Section tests (une fois les tests JUnit/Vitest écrits, documentez les
  scénarios).
- Section déploiement/supervision (une fois le §6.3 fait).

---

## 7. Pense-bête pour reprendre une session de travail

1. Vérifier que MongoDB tourne (`Get-Service MongoDB` sous Windows, ou
   `systemctl status mongod` sous Linux).
2. `cd backend && mvn spring-boot:run` (port 8083).
3. `cd frontend && ng serve` (port 4200).
4. Se connecter avec `admin@oliveconnect.tn` / `AdminOlive2026!` pour tout
   tester en tant qu'administrateur, ou s'inscrire comme agriculteur via
   `/inscription` pour tester ce parcours.
5. Pour tester les autres rôles (responsable de collecte, chef d'équipe...),
   créer les comptes via Swagger (`/swagger-ui.html`) avec le token admin,
   tant que l'écran de gestion des comptes (§6.1) n'existe pas côté
   frontend.
