# API de persistance — justification du choix

## Choix du SGBD : MongoDB

| Critère | MongoDB | Elasticsearch | Cassandra | Redis |
|---|---|---|---|---|
| Modèle documentaire riche (sous-documents imbriqués, ex. ressources affectées d'une tournée) | natif | possible mais pensé pour l'index inversé | modèle colonne, imbrication limitée | clé-valeur, pas adapté |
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
- **Requête géospatiale dérivée** pour la carte interactive :
  `findByLocalisationNear(Point point, Distance distance)` sur
  `VergerRepository` (Spring Data la traduit en `$nearSphere` sur l'index
  `2dsphere` de `localisation`, distance en kilomètres).
- **`MongoTemplate` + `Aggregation` (API Java)** pour :
  - le job planifié (`@Scheduled`) qui recalcule `statistiquesAgregees`
    (règle R7) via deux agrégations terminées par un `$facet`, écrites par
    upsert ;
  - les mises à jour atomiques conditionnelles (`$inc` sur le compteur
    `chargesPressoir.poidsRecu` du jour, avec la condition de capacité dans
    le filtre) et la réconciliation des compteurs (`$group` + `$merge`).
- **Validation de schéma** : Bean Validation (`@NotNull`, `@Min`…) côté DTO
  (frontière Controller), doublée d'un validateur MongoDB `$jsonSchema`
  (`validationAction: "error"`, cours diapo 5 et 35) sur `recoltes`,
  `receptionsPressoir`, `vergers` et `parcelles` — appliqué au démarrage par
  `DatabaseBootstrap.appliquerValidateursSchema` (via `collMod`/`create` selon
  que la collection existe déjà ; vérifié par `SchemaValidationIntegrationTest`), pour garantir l'intégrité même en cas d'écriture hors API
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

## Responsable logistique : ressources et calendrier

| Route | Rôles | Règle |
|---|---|---|
| `POST /api/ressources` | RESPONSABLE_LOGISTIQUE, ADMIN | attributs contrôlés selon le type (voir schéma §2.7) |
| `PUT /api/ressources/{id}` | RESPONSABLE_LOGISTIQUE, ADMIN | libellé et attributs ; le type ne change pas |
| `PATCH /api/ressources/{id}/statut?statut=` | RESPONSABLE_LOGISTIQUE, ADMIN | renvoie `{ressource, tourneesImpactees}` ; notifie les tournées à venir si la ressource devient indisponible |
| `GET /api/ressources/disponibilite?date=` | LOGISTIQUE, COLLECTE, ADMIN | inventaire à une date, avec le motif d'indisponibilité |
| `GET /api/tournees?du=&au=` | COLLECTE, LOGISTIQUE, ADMIN | calendrier de la semaine (ressources × jours) |

**Ressource en panne dans une tournée planifiée** : `GET /api/tournees`
renvoie l'état actuel de chaque ressource affectée (`ressources[].statut`),
ce qui permet à l'écran Tournées d'afficher les tournées à corriger ;
`PUT /api/tournees/{id}` refuse (409) de conserver une ressource en
maintenance ou hors service : il faut la retirer et en choisir une autre.

Le responsable de collecte consulte l'écran Ressources sans pouvoir le
modifier : les boutons d'état et de modification n'apparaissent que pour les
rôles autorisés par les `@PreAuthorize` ci-dessus.

## Responsable du pressoir : réceptions et capacité de traitement

| Route | Rôles | Rôle métier |
|---|---|---|
| `GET /api/pressoirs?jour=` | authentifié | pressoirs avec la charge et la capacité qui s'applique ce jour-là |
| `POST /api/pressoirs/{id}/receptions` | RESPONSABLE_PRESSOIR, ADMIN | pesée d'une benne : poids, qualité ; réserve la capacité du jour de façon atomique |
| `GET /api/pressoirs/{id}/capacites?du=&jours=` | authentifié | planning de capacité (7 jours par défaut, 31 au plus) |
| `PUT /api/pressoirs/{id}/capacites/{jour}` | RESPONSABLE_PRESSOIR, ADMIN | communique la capacité d'un jour (`{capacite, motif}`, 0 = fermé) ; notifie les responsables de collecte |
| `DELETE /api/pressoirs/{id}/capacites/{jour}` | RESPONSABLE_PRESSOIR, ADMIN | retour à la capacité habituelle |

- **Un pressoir = un compte** : `POST`/`PUT /api/utilisateurs` refusent (409)
  un compte RESPONSABLE_PRESSOIR sur un pressoir qui a déjà le sien ; l'écran
  Comptes grise ces pressoirs (index unique partiel, schéma §2.1).
- Un responsable de pressoir n'agit que sur **son** pressoir
  (`profil.pressoirId`) : l'id de l'URL est ignoré pour lui (même garde
  anti-IDOR que pour les réceptions).
- Une annonce porte sur aujourd'hui ou les 14 jours suivants (400 sinon).
- L'écran « Planifier une tournée » affiche, pour la date choisie, la place
  restante de chaque pressoir et la compare aux quantités estimées des
  récoltes cochées.

## Tableau de bord

| Route | Rôles | Rôle métier |
|---|---|---|
| `GET /api/statistiques?periode=aaaa-mm` | COLLECTE, PRESSOIR, ADMIN | un objet : indicateurs du mois, ceux du mois précédent (écarts), tendance sur 6 mois, pressoirs, classement des vergers |
| `GET /api/statistiques/verger/{id}` | COLLECTE, ADMIN | historique mensuel d'un verger |
| `POST /api/statistiques/recalculer?periode=` | ADMIN | recalcul immédiat d'un mois |

- **Vue selon le rôle** : pour un RESPONSABLE_PRESSOIR, les indicateurs et la
  tendance sont ceux de **son** pressoir (`type PRESSOIR`), et la liste des
  vergers est vide (moindre privilège) ; les autres rôles reçoivent la vue
  `GLOBAL`.
- Lecture en trois requêtes au plus : documents du mois (`{periode}`),
  tendance (`{type, cibleId, periode}`), noms des vergers (`$in`).

## Chef d'équipe sur le terrain et clôture d'une tournée

| Route | Rôles | Règle |
|---|---|---|
| `PATCH /api/tournees/{id}/demarrer` | CHEF_EQUIPE (sa tournée), ADMIN | tournée `PLANIFIEE`, jour prévu atteint ; vergers → `EN_COURS_RECOLTE` |
| `PATCH /api/tournees/{id}/avancement` | CHEF_EQUIPE (sa tournée), ADMIN | tournée `EN_COURS` ; avancement 0–1 et quantités partielles par récolte |
| `PATCH /api/tournees/{id}/vergers/{vergerId}/statut` | CHEF_EQUIPE (sa tournée), ADMIN | tournée `EN_COURS`, verger d'une récolte de la tournée, statut `EN_COURS_RECOLTE` ou `PROBLEME_SIGNALE` (motif obligatoire, notifié aux responsables de collecte et à l'agriculteur) |
| `PATCH /api/tournees/{id}/terminer` | CHEF_EQUIPE (sa tournée), ADMIN | quantité obligatoire pour chaque récolte ; vergers → `RECOLTE` (sauf autre récolte active) |

- **Moindre privilège** : le chef d'équipe n'a plus accès à la route
  générique `PATCH /api/vergers/{id}/statut` (réservée au responsable de
  collecte et à l'administrateur), qui lui permettait de modifier n'importe
  quel verger à tout moment. Le statut `RECOLTE` n'est jamais saisi : il est
  calculé par `terminer`, qui vérifie qu'aucune autre récolte du verger n'est
  encore active.
- **Clôture = verrouillage** : une tournée `TERMINEE` est figée (avancement,
  quantités, statuts des vergers) puisque ses chiffres ont été notifiés aux
  agriculteurs et alimentent le pressoir et le tableau de bord. Toute
  tentative renvoie 409 « Cette tournée a été clôturée le … : plus aucune
  modification n'est possible » (`TourneeService.verifierNonCloturee`).
  L'écran « Mes tournées » demande une confirmation récapitulant les
  quantités avant la clôture, puis affiche la tournée en lecture seule.
- **Notifications du chef d'équipe** : tournée assignée (planification ou
  changement de chef), modifiée (vergers ajoutés/retirés) ou annulée. La
  notification de planification est écrite dans la transaction de
  `planifier` : elle disparaît si la planification échoue.
- `GET /api/tournees/mes-tournees` renvoie pour chaque récolte la quantité
  déjà constatée et le statut actuel du verger (lectures groupées `$in`,
  pas de N+1) : la saisie reprend là où elle s'était arrêtée.

## Import périodique de données externes (III.2)

Le sujet (III.2) demande que les données proviennent de **deux sources
externes simulées**, chargées automatiquement et périodiquement après
contrôle de conformité. `DonneeExterneImportService` (un seul job
planifié, `oliveconnect.import.cron`) couvre les deux :

- **Référentiels** (identité et attributs stables) : variétés d'olive,
  pressoirs, ressources — fichiers `varietes.json`, `pressoirs.json`,
  `ressources.json` dans `backend/data-import/`.
- **Données dynamiques** (valeurs qui évoluent à chaque passage) :
  capacité disponible des pressoirs (`capacite-pressoirs.json`), météo et
  capteurs de maturité (déjà couverts, voir plus haut `donneesMeteo`/
  `donneesCapteurMaturite`).

Les référentiels sont importés avant les données dynamiques dans la même
exécution, pour qu'un pressoir tout juste créé soit déjà résolvable par
`capacite-pressoirs.json`.

**Contrôle de conformité par élément** : chaque DTO d'import expose
`erreursConformite()` (liste de raisons, vide si valide) plutôt qu'un
simple booléen — champs obligatoires, valeurs positives, coordonnées
GeoJSON dans leurs bornes (`longitude` ∈ [-180, 180], `latitude` ∈
[-90, 90]), et pour les ressources un type d'énumération **connu** : le
champ est lu en `String` (pas directement en `TypeRessource`) afin qu'une
valeur inconnue soit rejetée élément par élément plutôt que de faire
échouer la désérialisation Jackson de tout le fichier. Un élément non
conforme est journalisé (`log.warn`, avec la raison) et ignoré ; les
autres éléments du même fichier sont importés normalement.

**Idempotence par clé naturelle** : les référentiels externes n'ont pas
d'identifiant Mongo stable d'un import à l'autre, donc la clé de
correspondance est métier — nom de la variété, nom du pressoir, libellé
de la ressource (`findByNom`/`findByLibelle` sur le repository). Un
élément déjà présent est **mis à jour**, jamais recréé en double ; un
élément absent est créé. Les champs **opérationnels**, non portés par le
référentiel externe, ne sont jamais écrasés par une réimportation :
`capaciteJournaliere`/`responsablePressoirId` d'un pressoir existant,
`statut`/`responsableLogistiqueId` d'une ressource existante — seule
`capacite-pressoirs.json` (donnée dynamique, par construction) fait
évoluer `capaciteJournaliere`, et seulement sur un pressoir déjà connu
(un nom inconnu dans ce fichier est rejeté, pas créé). Elle ne touche pas
aux capacités **annoncées jour par jour** par le responsable du pressoir
(`chargesPressoir.capaciteAnnoncee`), qui priment sur la capacité habituelle
le jour concerné.

**Journal** : chaque import loggue le nombre d'éléments créés, mis à jour
et rejetés (`ResultatImport`), avec la raison de chaque rejet — observable
sans ouvrir la base.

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
  embarqué (ex. `AffectationRessource`) est une classe Java annotée simplement (pas de
  `@Document`), une référence est un champ `String`/`ObjectId` résolu
  explicitement dans le Service (pas de `@DBRef` automatique, pour garder
  la maîtrise des projections et des performances de lecture).

## Annexe — référence complète des endpoints

Générée depuis les contrôleurs (`@*Mapping` et `@PreAuthorize`, annotation de méthode sinon de classe).
`ConceptionCoherenceTest` vérifie que chaque endpoint du code figure ici. Abréviations des rôles :
AGRI, COLLECTE, CHEF, LOGISTIQUE, PRESSOIR, ADMIN ; « authentifié » = tout compte connecté ;
« public » = ouvert sans compte par `SecurityConfig` (`/api/auth/**`, `GET /api/vergers/public/**`).

### alerte

| Endpoint | Rôles | Méthode |
|---|---|---|
| `POST /api/alertes` | AGRI | `AlerteVergerController.signaler` |
| `GET /api/alertes` | COLLECTE, CHEF, ADMIN | `AlerteVergerController.findAll` |
| `GET /api/alertes/{id}/recoltes-en-attente` | COLLECTE, ADMIN | `AlerteVergerController.recoltesEnAttente` |
| `GET /api/alertes/solutions` | COLLECTE, ADMIN | `AlerteVergerController.solutions` |
| `POST /api/alertes/{id}/inviter-declaration` | COLLECTE, ADMIN | `AlerteVergerController.inviterDeclaration` |
| `GET /api/alertes/mes-signalements` | AGRI | `AlerteVergerController.mesSignalements` |
| `GET /api/alertes/{id}` | authentifié | `AlerteVergerController.findById` |
| `PATCH /api/alertes/{id}/traiter` | COLLECTE, ADMIN | `AlerteVergerController.traiter` |

### auth

| Endpoint | Rôles | Méthode |
|---|---|---|
| `POST /api/auth/login` | public | `AuthController.login` |
| `POST /api/auth/inscription` | public | `AuthController.inscription` |

### donneeexterne

| Endpoint | Rôles | Méthode |
|---|---|---|
| `GET /api/donnees-externes/meteo/{vergerId}` | authentifié | `DonneeExterneController.meteoParVerger` |
| `GET /api/donnees-externes/meteo/{vergerId}/recentes` | authentifié | `DonneeExterneController.meteoRecente` |
| `GET /api/donnees-externes/meteo/{vergerId}/derniere` | authentifié | `DonneeExterneController.derniereMeteo` |
| `GET /api/donnees-externes/maturite/{vergerId}` | authentifié | `DonneeExterneController.maturiteParVerger` |
| `GET /api/donnees-externes/maturite/{vergerId}/recentes` | authentifié | `DonneeExterneController.maturiteRecente` |
| `GET /api/donnees-externes/maturite/{vergerId}/derniere` | authentifié | `DonneeExterneController.derniereMaturite` |
| `GET /api/donnees-externes/verger/{vergerId}/detail` | authentifié | `DonneeExterneController.detailVerger` |
| `GET /api/donnees-externes/imports` | ADMIN | `DonneeExterneController.dernierImport` |
| `POST /api/donnees-externes/importer` | ADMIN | `DonneeExterneController.declencherImportManuel` |

### notification

| Endpoint | Rôles | Méthode |
|---|---|---|
| `GET /api/notifications` | authentifié | `NotificationController.mesNotifications` |
| `GET /api/notifications/non-lues/count` | authentifié | `NotificationController.compterNonLues` |
| `PATCH /api/notifications/lues` | authentifié | `NotificationController.marquerToutesLues` |
| `PATCH /api/notifications/{id}/lue` | authentifié | `NotificationController.marquerLue` |

### pressoir

| Endpoint | Rôles | Méthode |
|---|---|---|
| `POST /api/pressoirs` | ADMIN | `PressoirController.create` |
| `GET /api/pressoirs` | authentifié | `PressoirController.findAll` |
| `GET /api/pressoirs/{id}` | authentifié | `PressoirController.findById` |
| `GET /api/pressoirs/{id}/capacites` | authentifié | `PressoirController.capacites` |
| `PUT /api/pressoirs/{id}/capacites/{jour}` | PRESSOIR, ADMIN | `PressoirController.annoncerCapacite` |
| `DELETE /api/pressoirs/{id}/capacites/{jour}` | PRESSOIR, ADMIN | `PressoirController.retablirCapacite` |
| `POST /api/pressoirs/{id}/receptions` | PRESSOIR, ADMIN | `PressoirController.enregistrerReception` |
| `GET /api/pressoirs/{id}/receptions` | PRESSOIR, COLLECTE, ADMIN | `PressoirController.receptionsPressoir` |
| `GET /api/pressoirs/receptions/par-tournee/{tourneeId}` | PRESSOIR, COLLECTE, ADMIN | `PressoirController.receptionsParTournee` |

### recolte

| Endpoint | Rôles | Méthode |
|---|---|---|
| `POST /api/recoltes` | AGRI | `RecolteController.declarer` |
| `GET /api/recoltes` | COLLECTE, ADMIN | `RecolteController.findAll` |
| `GET /api/recoltes/mes-recoltes` | AGRI | `RecolteController.mesRecoltes` |
| `GET /api/recoltes/{id}` | authentifié | `RecolteController.findById` |
| `PUT /api/recoltes/{id}` | AGRI | `RecolteController.modifier` |
| `PATCH /api/recoltes/{id}/annuler` | AGRI | `RecolteController.annuler` |
| `PATCH /api/recoltes/{id}/valider` | COLLECTE, ADMIN | `RecolteController.valider` |

### ressource

| Endpoint | Rôles | Méthode |
|---|---|---|
| `POST /api/ressources` | LOGISTIQUE, ADMIN | `RessourceController.create` |
| `GET /api/ressources` | LOGISTIQUE, COLLECTE, ADMIN | `RessourceController.findAll` |
| `GET /api/ressources/disponibles` | LOGISTIQUE, COLLECTE, ADMIN | `RessourceController.disponibles` |
| `GET /api/ressources/disponibilite` | LOGISTIQUE, COLLECTE, ADMIN | `RessourceController.disponibilite` |
| `GET /api/ressources/bennes-disponibles` | PRESSOIR, ADMIN | `RessourceController.bennesDisponibles` |
| `GET /api/ressources/{id}` | LOGISTIQUE, COLLECTE, ADMIN | `RessourceController.findById` |
| `GET /api/ressources/{id}/calendrier` | LOGISTIQUE, COLLECTE, ADMIN | `RessourceController.calendrier` |
| `PUT /api/ressources/{id}` | LOGISTIQUE, ADMIN | `RessourceController.modifier` |
| `PATCH /api/ressources/{id}/statut` | LOGISTIQUE, ADMIN | `RessourceController.changerStatut` |

### statistique

| Endpoint | Rôles | Méthode |
|---|---|---|
| `GET /api/statistiques` | COLLECTE, PRESSOIR, ADMIN | `StatistiqueController.tableauDeBord` |
| `GET /api/statistiques/verger/{vergerId}` | COLLECTE, ADMIN | `StatistiqueController.historiqueVerger` |
| `POST /api/statistiques/recalculer` | ADMIN | `StatistiqueController.recalculerManuellement` |

### tournee

| Endpoint | Rôles | Méthode |
|---|---|---|
| `POST /api/tournees` | COLLECTE, ADMIN | `TourneeController.planifier` |
| `GET /api/tournees` | COLLECTE, LOGISTIQUE, ADMIN | `TourneeController.findAll` |
| `GET /api/tournees/mes-tournees` | CHEF | `TourneeController.mesTournees` |
| `GET /api/tournees/recevables` | PRESSOIR, ADMIN | `TourneeController.recevables` |
| `GET /api/tournees/{id}/details` | COLLECTE, LOGISTIQUE, ADMIN | `TourneeController.details` |
| `PUT /api/tournees/{id}` | COLLECTE, ADMIN | `TourneeController.modifier` |
| `GET /api/tournees/{id}` | authentifié | `TourneeController.findById` |
| `PATCH /api/tournees/{id}/demarrer` | CHEF, ADMIN | `TourneeController.demarrer` |
| `PATCH /api/tournees/{id}/avancement` | CHEF, ADMIN | `TourneeController.mettreAJourAvancement` |
| `PATCH /api/tournees/{id}/vergers/{vergerId}/statut` | CHEF, ADMIN | `TourneeController.mettreAJourStatutVerger` |
| `PATCH /api/tournees/{id}/terminer` | CHEF, ADMIN | `TourneeController.terminer` |
| `PATCH /api/tournees/{id}/annuler` | COLLECTE, ADMIN | `TourneeController.annuler` |

### utilisateur

| Endpoint | Rôles | Méthode |
|---|---|---|
| `POST /api/utilisateurs` | ADMIN | `UtilisateurController.create` |
| `GET /api/utilisateurs` | ADMIN, COLLECTE, LOGISTIQUE | `UtilisateurController.findAll` |
| `GET /api/utilisateurs/demandes-en-attente` | ADMIN | `UtilisateurController.demandesEnAttente` |
| `PATCH /api/utilisateurs/{id}/valider` | ADMIN | `UtilisateurController.valider` |
| `PATCH /api/utilisateurs/{id}/refuser` | ADMIN | `UtilisateurController.refuser` |
| `GET /api/utilisateurs/moi` | authentifié | `UtilisateurController.moi` |
| `PUT /api/utilisateurs/moi` | authentifié | `UtilisateurController.updateMoi` |
| `PATCH /api/utilisateurs/moi/mot-de-passe` | authentifié | `UtilisateurController.changerMonMotDePasse` |
| `PATCH /api/utilisateurs/moi/visite-guidee` | authentifié | `UtilisateurController.marquerVisiteGuideeVue` |
| `GET /api/utilisateurs/{id}` | ADMIN | `UtilisateurController.findById` |
| `PUT /api/utilisateurs/{id}` | ADMIN | `UtilisateurController.update` |
| `PATCH /api/utilisateurs/{id}/desactiver` | ADMIN | `UtilisateurController.desactiver` |
| `PATCH /api/utilisateurs/{id}/activer` | ADMIN | `UtilisateurController.activer` |
| `PATCH /api/utilisateurs/{id}/mot-de-passe` | ADMIN | `UtilisateurController.reinitialiserMotDePasse` |

### variete

| Endpoint | Rôles | Méthode |
|---|---|---|
| `GET /api/varietes-olive` | authentifié | `VarieteOliveController.findAll` |
| `GET /api/varietes-olive/{id}` | authentifié | `VarieteOliveController.findById` |
| `POST /api/varietes-olive` | ADMIN, LOGISTIQUE | `VarieteOliveController.create` |
| `PUT /api/varietes-olive/{id}` | ADMIN, LOGISTIQUE | `VarieteOliveController.update` |
| `DELETE /api/varietes-olive/{id}` | ADMIN | `VarieteOliveController.delete` |

### verger

| Endpoint | Rôles | Méthode |
|---|---|---|
| `POST /api/vergers` | AGRI, COLLECTE, ADMIN | `VergerController.create` |
| `GET /api/vergers` | authentifié | `VergerController.findAll` |
| `GET /api/vergers/public/carte` | public | `VergerController.cartePublique` |
| `GET /api/vergers/proches` | authentifié | `VergerController.proches` |
| `GET /api/vergers/{id}` | authentifié | `VergerController.findById` |
| `GET /api/vergers/{id}/parcelles` | authentifié | `VergerController.parcelles` |
| `PATCH /api/vergers/{id}/statut` | COLLECTE, ADMIN | `VergerController.updateStatut` |
| `PATCH /api/vergers/{id}/maturite` | AGRI, COLLECTE, ADMIN | `VergerController.updateMaturite` |
