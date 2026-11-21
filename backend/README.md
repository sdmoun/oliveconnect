# OliveConnect API

API Spring Boot (Java 21) de la plateforme OliveConnect, backée par MongoDB.
Voir `docs/conception/` à la racine du dépôt pour le diagramme de classes,
le schéma NoSQL et les règles de transformation qui ont guidé ce code.

## Prérequis

- Java 21, Maven (fournis par le `pom.xml`)
- Une instance MongoDB locale sur `mongodb://localhost:27017` (ou définir
  la variable d'environnement `MONGODB_URI`)

## Lancer l'API

```bash
mvn spring-boot:run
```

Au premier démarrage sur une base vide, un compte administrateur est créé
automatiquement : `admin@oliveconnect.tn` / `AdminOlive2026!`
(surchageable via `oliveconnect.admin.email` / `oliveconnect.admin.mot-de-passe`).

- API : http://localhost:8083/api
- Documentation interactive : http://localhost:8083/swagger-ui.html
- Authentification : `POST /api/auth/login` puis `POST /api/auth/inscription`
  (inscription libre réservée au rôle AGRICULTEUR ; les autres comptes sont
  créés par un administrateur via `POST /api/utilisateurs`).

## Import des données externes simulées

Déposer des fichiers `meteo.json` et `capteurs-maturite.json` (voir
`data-import/` pour le format) dans le répertoire `oliveconnect.import.data-dir`
(par défaut `./data-import`). Un job planifié (`oliveconnect.import.cron`,
toutes les heures par défaut) les importe automatiquement après contrôle de
conformité ; un administrateur peut aussi déclencher l'import manuellement
via `POST /api/donnees-externes/importer`.

## Tableau de bord

Les indicateurs sont recalculés périodiquement (`oliveconnect.statistiques.cron`,
toutes les 30 minutes par défaut) par pipeline d'agrégation MongoDB et exposés
en lecture seule via `GET /api/statistiques`. Un administrateur peut forcer
le recalcul via `POST /api/statistiques/recalculer`.

## Tests

```bash
mvn test
```

Le test de contexte (`OliveConnectApiApplicationTests`) démarre une instance
MongoDB embarquée (Flapdoodle) : aucune base externe n'est nécessaire pour
les tests.

## Structure du code

Organisation par module métier (`utilisateur`, `verger`, `alerte`, `recolte`,
`ressource`, `tournee`, `pressoir`, `notification`, `donneeexterne`,
`statistique`), chacun suivant les couches Controller → Service → Repository
(Spring Data MongoDB) → Entity, conformément au cahier des charges.
