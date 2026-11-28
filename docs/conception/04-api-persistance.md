# API de persistance — justification du choix

## Choix du SGBD : MongoDB

| Critère | MongoDB | Elasticsearch | Cassandra | Redis |
|---|---|---|---|---|
| Modèle documentaire riche (vergers/parcelles imbriqués) | natif | possible mais pensé pour l'index inversé | modèle colonne, imbrication limitée | clé-valeur, pas adapté |
| Requêtes géospatiales (carte interactive) | `2dsphere` natif | très fort mais coûte une 2e techno pour le reste | faible | aucun |
| Cohérence par document, mises à jour atomiques (`$inc` capacité pressoir) | oui | non (orienté recherche/analytique) | tunable consistency, plus complexe à opérer pour une équipe de 3 | oui mais pas de requêtes riches |
| Collections time series natives (météo/capteurs) | oui (MongoDB 5+) | rollup/ILM possible mais plus lourd à mettre en place | adapté nativement mais perd le modèle documentaire pour le reste | TTL seulement |
| Spring Data | `spring-boot-starter-data-mongodb` mature, repositories + `@Query` + agrégations | `spring-data-elasticsearch` plus bas niveau, moins idiomatique pour du CRUD | `spring-data-cassandra` impose de modéliser par requête (dénormalisation extrême) | `spring-data-redis` sans requêtes riches |
| Un seul SGBD pour tout le périmètre retenu | **oui** | non (nécessiterait Mongo/Postgres en plus pour le CRUD) | non (nécessiterait un moteur de recherche à côté) | non |

**Décision** : MongoDB seul couvre les quatre fonctionnalités retenues
(collectes/vergers/carte, alertes, ressources, tableau de bord) sans
combiner plusieurs SGBD, ce qui simplifie le déploiement (section V) pour
une équipe de 3 étudiants.

## API Spring Data retenue : Spring Data MongoDB

- **Repositories** : `MongoRepository<Entity, String>` pour les opérations
  CRUD standard de chaque collection racine (`VergerRepository`,
  `RecolteRepository`, `TourneeRepository`, `RessourceRepository`,
  `AlerteVergerRepository`, …).
- **Requêtes dérivées** pour les cas simples :
  `findByAgriculteurIdAndStatut(String agriculteurId, StatutVerger statut)`
  sur `VergerRepository`.
- **`@Query` avec opérateurs géospatiaux** pour la carte interactive :
  `@Query("{ 'localisation': { $nearSphere: { $geometry: ?0, $maxDistance: ?1 } } }")`.
- **`MongoTemplate` + `Aggregation` (API Java)** pour :
  - le job planifié (`@Scheduled`) qui recalcule `statistiquesAgregees`
    (règle R7) via un pipeline `$group` + `$merge` ;
  - les mises à jour atomiques (`$inc` sur `capaciteDisponible` d'un
    pressoir).
- **Validation de schéma** : Bean Validation (`@NotNull`, `@Min`…) côté DTO
  (frontière Controller), doublée d'un validateur MongoDB `$jsonSchema`
  (`validationAction: "error"`, cours diapo 5 et 35) sur `recoltes`,
  `receptionsPressoir` et `vergers` — appliqué au démarrage par
  `SchemaValidationConfig` (via `collMod`/`create` selon que la collection
  existe déjà), pour garantir l'intégrité même en cas d'écriture hors API
  (import des flux externes, section III.2).
- **Index déclaratifs** : annotations `@Indexed`, `@GeoSpatialIndexed`,
  `@CompoundIndex` sur les entités, appliqués au démarrage
  (`MongoMappingContext` + `IndexOperations`), plutôt que des scripts
  d'index manuels — garantit que le schéma d'index documenté en
  [02-schema-nosql.md](02-schema-nosql.md) reste synchronisé avec le code.

## Architecture en couches (rappel du cahier des charges IV.1)

```
Controller  →  Service  →  Repository (Spring Data MongoDB)  →  Entity (@Document)
```
- Les `Entity` correspondent aux classes du diagramme (§1), chacune annotée
  `@Document(collection = "...")`.
- Les DTO (hors diagramme de classes métier) assurent la frontière
  Controller ↔ Frontend Angular, évitant d'exposer directement les
  documents Mongo (notamment `motDePasseHash`).
- Les règles R1 à R10 sont appliquées au niveau Entity : un sous-document
  embarqué (ex. `Parcelle`) est une classe Java annotée simplement (pas de
  `@Document`), une référence est un champ `String`/`ObjectId` résolu
  explicitement dans le Service (pas de `@DBRef` automatique, pour garder
  la maîtrise des projections et des performances de lecture).
