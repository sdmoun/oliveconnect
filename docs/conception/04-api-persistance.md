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

## Transactions : planifier vs démarrer/terminer (diapo 24)

Le cours (diapo 24) distingue deux façons d'obtenir la cohérence d'une
séquence d'écritures : la **transaction** (utile quand une règle métier ne
peut être vérifiée qu'*après* une première écriture, donc avec un vrai
risque de rollback) et la **validation amont** (toutes les règles sont
vérifiées *avant* la première écriture, donc rien à annuler).

- **`TourneeService.planifier` : `@Transactional`.** La disponibilité d'une
  ressource (`RessourceService.estDisponible`) est revérifiée *après* que
  des récoltes aient déjà été affectées à la tournée et qu'une notification
  ait été envoyée à l'agriculteur — si une ressource s'avère indisponible à
  ce stade, tout (tournée, affectations de récoltes) doit être annulé : un
  vrai scénario de rollback.
- **`TourneeService.demarrer`/`terminer` : pas de `@Transactional`.** Pour
  ces deux méthodes, toutes les vérifications (accès du chef, statut de la
  tournée, complétude des quantités pour `terminer`, appartenance de chaque
  `recolteId` à la tournée) ont lieu avant la première écriture ; aucune
  règle métier ne peut plus échouer pendant la boucle d'écriture qui suit.
  La cohérence vient de la validation amont, pas du rollback — contrainte
  également pratique : les transactions MongoDB exigent un replica set, que
  ces deux opérations n'ont pas besoin d'imposer puisqu'elles n'en tirent
  aucun bénéfice de cohérence supplémentaire.

  Deux propriétés renforcent spécifiquement `terminer` (qui écrit dans
  plusieurs récoltes puis le verger puis la tournée, sans transaction) :
  - la **tournée est sauvegardée en dernier** : si l'écriture d'une récolte
    échoue en cours de boucle (panne infra), la tournée reste `EN_COURS` en
    base plutôt que de rester dans un état incohérent ;
  - `RecolteService.terminer` est **idempotent** : rejouer la même requête
    (même `recolteId`, même quantité) sur une récolte déjà `TERMINEE` ne lève
    aucune erreur, puisque la méthode réécrit statut + quantité sans jamais
    comparer à l'état courant. Un chef peut donc renvoyer sans risque la
    même requête `PATCH /terminer` après une erreur réseau ou un timeout.

  Effet de bord non bloquant : le recalcul du tableau de bord
  (`StatistiqueAggregationService.recalculer`) est déclenché après la
  sauvegarde de la tournée, mais son échec est seulement journalisé — une
  tournée déjà entièrement sauvegardée ne doit jamais être renvoyée en échec
  (500) à cause d'un problème sur la vue pré-calculée, qui sera de toute
  façon recalculée par le job planifié (`0 0,30 * * * *`, toutes les 30 min).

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
