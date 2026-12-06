# Schéma NoSQL (MongoDB) — OliveConnect

SGBD retenu : **MongoDB** (via Spring Data MongoDB). Justifié en détail dans
[04-api-persistance.md](04-api-persistance.md).

Convention : les identifiants référencés sont des `ObjectId` Mongo stockés
sous forme de `DBRef`-like manuel (`xxxId: ObjectId`) plutôt que des `DBRef`
natifs, pour rester compatibles avec les projections légères et les index.

## 1. Vue d'ensemble des collections

| # | Collection | Nature | Volume / croissance |
|---|-----------|--------|----------------------|
| 1 | `utilisateurs` | référentiel | centaines, croissance lente |
| 2 | `varietesOlive` | référentiel | dizaine, statique |
| 3 | `vergers` | métier | centaines, stable |
| 4 | `parcelles` | métier | jusqu'à des centaines **par verger** |
| 5 | `alertes` | métier, forte écriture | pic en saison |
| 6 | `recoltes` | métier | centaines/saison |
| 7 | `tournees` | métier | dizaines/jour en saison |
| 8 | `ressources` | métier | centaines, stable |
| 9 | `pressoirs` | référentiel | quelques unités |
| 10 | `receptionsPressoir` | métier, forte écriture | plusieurs/tournée |
| 10 bis | `chargesPressoir` | compteur pré-calculé (motif Computed) | un document par pressoir et par jour |
| 11 | `notifications` | métier, volatile | forte écriture, TTL |
| 12 | `donneesMeteo` | **time series** | très forte écriture |
| 13 | `donneesCapteurMaturite` | **time series** | très forte écriture |
| 14 | `statistiquesAgregees` | vue matérialisée | recalculée, petite |

## 2. Détail par collection

### 2.1 `utilisateurs`
Toutes les classes filles de `Utilisateur` sont fusionnées dans **une seule
collection** avec un champ discriminant `role`, et un sous-document
`profil` propre à chaque rôle (ex. `cin`/`adresse` pour un agriculteur).

```json
{
  "_id": ObjectId,
  "nom": "...", "prenom": "...", "email": "...",
  "motDePasseHash": "...", "telephone": "...",
  "role": "AGRICULTEUR",
  "actif": true,
  "statutCompte": "VALIDE",
  "visiteGuideeVue": false,
  "dateCreation": ISODate,
  "profil": { "cin": "...", "adresse": "...", "pressoirId": "…" }
}
```
- `statutCompte` (`EN_ATTENTE` / `VALIDE` / `REFUSE`) : un agriculteur qui
  s'inscrit crée une demande `EN_ATTENTE`, que l'administrateur valide ou
  refuse ; les comptes créés par l'administrateur sont `VALIDE` d'emblée. La
  file des demandes (`findByRoleAndStatutCompte`) filtre par égalité sur
  `role`, servi par l'index `{role: 1}`.
- `visiteGuideeVue` (aide en ligne, sujet §III.1) : `false` tant que
  l'utilisateur n'a ni suivi ni refusé la visite guidée, qui lui est alors
  proposée à la connexion (renvoyé par `POST /auth/login`). **Imbriqué dans le
  document utilisateur** : c'est un attribut du compte, lu à chaque connexion
  avec le reste du document (aucune requête de plus), jamais interrogé seul ;
  donc **pas d'index** (règle R11 : un index se justifie par une requête). Sur
  le compte plutôt que dans le navigateur : la visite n'est proposée qu'une
  fois, même en passant du téléphone au PC. Un ancien document sans la clé se
  lit `false`.
- `profil.pressoirId` n'existe que pour un RESPONSABLE_PRESSOIR (son pressoir).
- **Index** : `{email: 1}` unique (authentification) ; `{role: 1}` (liste des
  utilisateurs par rôle, `GET /utilisateurs?role=...`) ;
  `{"profil.pressoirId": 1}` **unique partiel** (`un_compte_par_pressoir`,
  `partialFilterExpression: {role: "RESPONSABLE_PRESSOIR", "profil.pressoirId": {$type: "string"}}`) :
  **chaque pressoir a son compte, et un seul** (association 1–1 du
  diagramme). Partiel, parce qu'un index unique ordinaire verrait tous les
  comptes sans pressoir (agriculteurs, chefs…) en doublon sur la valeur
  absente (`null`). Le service vérifie la règle avant d'écrire (message
  clair, 409) ; l'index la garantit même face à deux créations simultanées.
- Raison d'une collection unique : l'authentification/connexion interroge
  « un utilisateur par email » indépendamment du rôle ; séparer en
  collections par rôle obligerait soit un scatter-gather au login, soit une
  collection de redirection — complexité non justifiée vu le volume
  (quelques centaines de comptes).

### 2.2 `varietesOlive`
```json
{ "_id": ObjectId, "nom": "Chemlali", "typeHuile": "Extra vierge",
  "periodeMaturiteTypique": "Octobre-Décembre" }
```
Référentiel simple, chargé par le flux externe (III.2). Pas de référence
circulaire : les parcelles copient un **instantané dénormalisé**
`{ varieteId, nom }` plutôt qu'une jointure à chaque lecture.
- **Index** : aucun index spécifique nécessaire (collection minuscule).

### 2.3 `vergers`
```json
{
  "_id": ObjectId,
  "nom": "...",
  "agriculteurId": ObjectId,
  "localisation": { "type": "Point", "coordinates": [lon, lat] },
  "superficie": 3.5,
  "statut": "MATURITE_OPTIMALE",
  "niveauMaturite": 0.82,
  "dateDerniereMesureMaturite": ISODate,
  "dateCreation": ISODate
}
```
- **Plus de tableau `parcelles`** : les parcelles sont dans leur propre
  collection (§2.3 bis) et référencent leur verger. Un premier jet les
  embarquait, en supposant « quelques parcelles par verger » ; mais un grand
  verger peut en compter **des centaines**, ce qui place la relation dans le
  cas **un-à-plusieurs** du cours (diapo 9 : *« centaines à milliers →
  Référencer : l'id du parent dans chaque enfant »*), et non plus
  un-à-peu. Un tableau embarqué de cette taille alourdirait chaque lecture
  de la liste et de la carte (le document entier est relu à chaque fois) et
  chaque réécriture du verger (diapo 27, *« Tout imbriquer »*).
- **Index** : `{localisation: "2dsphere"}` (carte interactive, recherche de
  proximité) ; `{agriculteurId: 1, statut: 1}` composé — sert à la fois
  `findByAgriculteurId` seul (préfixe) et `findByAgriculteurIdAndStatut`
  (égalité sur les deux champs, cf. règle ESR, diapo 52) ; `{statut: 1}`
  séparé, car un filtre par statut seul n'est pas préfixe du composé
  précédent (diapo 51 : *« score seul : non, ce n'est pas un préfixe »*).
- Répond à l'exigence de performance (carte < 10 s) : une requête géospatiale
  indexée sur une collection de quelques centaines de documents est
  immédiate.
- **Validateur `$jsonSchema`** (`validationAction: "error"`, cours diapo 5 et
  35) : `nom`, `agriculteurId`, `localisation`, `superficie`, `statut`
  obligatoires ; `statut` restreint à l'énumération `StatutVerger` ;
  `localisation` validée comme un GeoJSON `Point` (`type` + `coordinates` à
  2 éléments). Appliqué au démarrage par `DatabaseBootstrap`.
- **Cardinalité `1..*` (au moins une parcelle)** : tant que les parcelles
  étaient embarquées, le validateur l'imposait en base (`minItems: 1`). Un
  validateur ne voit qu'**un document à la fois** : il ne peut plus vérifier
  qu'un verger possède au moins un document dans une *autre* collection. La
  règle est donc imposée côté applicatif uniquement, par `@NotEmpty` sur
  `CreateVergerRequest.parcelles` (testé par `CreateVergerValidationTest`).

### 2.3 bis `parcelles`
```json
{
  "_id": ObjectId,
  "vergerId": "…",
  "nom": "P1",
  "superficie": 1.2,
  "nombreArbres": 140,
  "niveauMaturite": 0.8,
  "variete": { "varieteId": "…", "nom": "Chemlali" }
}
```
- **Référence portée par l'enfant** (`vergerId`), conformément au cas
  un-à-plusieurs du cours — et **pas** un tableau `parcelleIds` côté verger,
  qui reproduirait exactement le tableau non borné qu'on cherche à éviter
  (diapo 13).
- `variete` reste un **instantané dénormalisé** de `VarieteOlive` (règle
  R4) : nom affiché sans jointure.
- **Index** : `{vergerId: 1}` — sert les deux seules requêtes : « les
  parcelles de ce verger » (`GET /api/vergers/{id}/parcelles`,
  `ParcelleRepository.findByVergerIdOrderByNomAsc`) et le résumé groupé
  ci-dessous.
- **Résumé sans N+1** : la liste des vergers n'affiche que le **nombre** de
  parcelles (`VergerResponse.nombreParcelles`) et la carte publique les
  **variétés** distinctes. Les deux viennent d'**une seule agrégation**
  pour toute la liste (`ParcelleService.resumerParVerger`) :
  `$match {vergerId: {$in: [...]}}` (servi par l'index) puis
  `$group {_id: "$vergerId", nombre: {$sum: 1}, varietes: {$addToSet:
  "$variete.nom"}}` — jamais une requête par verger.
- **Prix de la référence : plus d'écriture atomique**. Créer un verger
  écrit désormais dans deux collections (`vergers` puis `parcelles` en un
  seul `insertMany`) ; le cours le rappelle (diapo 24 : *« ce qui doit
  changer ensemble gagne à être imbriqué »*). Pas de transaction (l'embedded
  Mongo des tests n'est pas en replica set, même raisonnement que
  `TourneeService.demarrer`) : toutes les règles sont vérifiées **avant** la
  première écriture, et si l'écriture des parcelles échoue malgré tout,
  `VergerService.create` **compense** en supprimant le verger créé.
- **Règle métier — somme des parcelles** : une parcelle est une subdivision
  physique de son verger, donc `Σ parcelles.superficie ≤ vergers.superficie`.
  Un `$jsonSchema` ne voit qu'un document à la fois, pas une somme sur
  plusieurs ; la contrainte est donc appliquée dans
  `ParcelleService.verifierSuperficie`, qui lève `RequeteInvalideException`
  → 400 si dépassée.
- **Validateur `$jsonSchema`** : `vergerId`, `nom`, `superficie`
  obligatoires ; `superficie` et `nombreArbres` positifs ou nuls.
- **Migration** : `DatabaseBootstrap.migrerParcellesEmbarquees` déplace au
  démarrage les parcelles des anciens vergers (tableau embarqué) vers cette
  collection, puis retire le tableau. Idempotente (upsert par `_id`),
  testée par `MigrationParcellesTest`.

### 2.4 `alertes`
```json
{
  "_id": ObjectId,
  "vergerId": ObjectId,
  "vergerSnapshot": { "nom": "...", "localisation": {...} },
  "agriculteurId": ObjectId,
  "type": "RAVAGEUR",
  "description": "...",
  "geolocalisation": { "type": "Point", "coordinates": [lon, lat] },
  "statut": "NOUVELLE",
  "dateSignalement": ISODate,
  "traitePar": ObjectId,
  "dateTraitement": ISODate
}
```
- **Référencée** (pas embarquée dans `vergers`) : les alertes ont un cycle de
  vie et un volume d'écriture propres (pic en saison), indépendants du
  document verger qui ne doit pas grossir/être réécrit à chaque alerte.
- `vergerSnapshot` dénormalise nom + localisation pour afficher la carte des
  alertes sans jointure.
- **Index** : `{statut: 1, dateSignalement: -1}` (file de traitement) ;
  `{geolocalisation: "2dsphere"}` ; `{agriculteurId: 1}` (« mes signalements »,
  `findByAgriculteurId`). Pas d'index sur `vergerId` : aucune requête ne
  filtre dessus ; l'ancien `vergerId_1` est supprimé au démarrage (R11).
- **Solution proposée selon le type** (`GET /api/alertes/solutions`,
  RESPONSABLE_COLLECTE/ADMINISTRATEUR ; règle dans `AlerteSolutionService`) :
  `MATURITE_OPTIMALE` → planifier la récolte ; `RAVAGEUR` → récolte
  anticipée + traitement ; `PLUIE` → reporter une récolte dont la tournée
  tombe dans les 48 h ; `AUTRE` → contacter l'agriculteur. Chaque solution
  liste les récoltes actives du verger (`DEMANDEE` → valider, `VALIDEE` →
  planifier, `PLANIFIEE` → modifier la tournée) ; s'il n'y en a aucune,
  `POST /api/alertes/{id}/inviter-declaration` notifie l'agriculteur
  (`INVITATION_RECOLTE`) et passe l'alerte `EN_COURS_TRAITEMENT`. Calcul
  **groupé** pour toute la file, une requête par collection et non une par
  alerte : alertes ouvertes (`statut $in`, servie par
  `{statut: 1, dateSignalement: -1}` : égalité puis tri, ESR) ; récoltes
  `{statut: {$in: [DEMANDEE, VALIDEE, PLANIFIEE]}, vergerId: {$in: …}}`
  (préfixe `statut` de `{statut: 1, dateSouhaitee: 1}`, `vergerId` filtré
  sur le petit ensemble des récoltes en cours — pas d'index ajouté sur
  `recoltes`, collection très écrite) ; tournées et agriculteurs par
  `_id $in`.

### 2.5 `recoltes`
```json
{
  "_id": ObjectId,
  "vergerId": ObjectId,
  "agriculteurId": ObjectId,
  "type": "URGENTE",
  "statut": "VALIDEE",
  "dateSouhaitee": ISODate,
  "quantiteEstimee": 1200,
  "quantiteRecoltee": null,
  "tourneeId": null,
  "commentaire": "...",
  "dateCreation": ISODate,
  "dateModification": ISODate
}
```
- **Collection propre, référencée depuis `tournees`** (`tournees.recolteIds`,
  voir 2.6) plutôt qu'embarquée dans la tournée : la récolte a son propre
  cycle de vie — elle est déclarée par l'agriculteur (`DEMANDEE`) *avant*
  qu'aucune tournée n'existe, peut être consultée/modifiée/annulée
  indépendamment de l'état de planification (section du sujet : « avant le
  démarrage de la tournée »), et survit à l'annulation de sa tournée (elle
  repasse `VALIDEE`, `tourneeId` remis à `null`, pour être replanifiée).
- **Référence dans les deux sens** : `tournees.recolteIds` est la liste
  utilisée pour le planning (point d'entrée « que contient cette tournée ? »,
  règle R6) ; `recoltes.tourneeId` est une référence inverse, simple valeur
  (jamais un tableau, donc bornée), écrite par
  `RecolteService.affecterATournee` / `retirerDeTournee` en même temps que
  le statut, pour que « Mes récoltes » indique à l'agriculteur la tournée de
  sa récolte sans lire `tournees`. Elle est seulement **renvoyée** dans la
  réponse (`RecolteResponse.tourneeId`), jamais utilisée comme filtre de
  requête — d'où l'absence d'index ci-dessous.
- **Garder les deux côtés cohérents** (coût d'une référence dans les deux
  sens) : toute opération qui détache une récolte de sa tournée défait les
  deux côtés. Annulation d'une récolte planifiée par l'agriculteur
  (`RecolteService.annuler`) : `$pull` atomique de son id dans
  `tournees.recolteIds` (`TourneeRepository.retirerRecolte`, déclenché par
  l'événement `RecolteAnnuleeEvent` pour éviter une dépendance circulaire
  récolte → tournée), puis `tourneeId` remis à `null`. Sans cela, le
  démarrage de la tournée faisait repasser la récolte annulée `EN_COURS`.
  Garde-fou : `RecolteService.demarrer` n'accepte qu'une récolte `PLANIFIEE`.
  Les données antérieures sont nettoyées au démarrage par
  `DatabaseBootstrap.retirerRecoltesAnnuleesDesTournees`.
- **Index** : `{agriculteurId: 1}` (« mes récoltes ») ; `{statut: 1,
  dateSouhaitee: 1}` (égalité puis tri, règle ESR — file de planification du
  responsable de collecte). Aucun index sur `vergerId`/`tourneeId` : aucune
  requête du code ne filtre dessus (diapo 58 : *« n'indexer que les champs
  utilisés par les requêtes fréquentes »*).
- **Validateur `$jsonSchema`** : `vergerId`, `agriculteurId`, `type`,
  `statut`, `dateSouhaitee`, `quantiteEstimee` obligatoires ; `type`/`statut`
  restreints à leurs énumérations ; `quantiteEstimee` strictement positive.

### 2.6 `tournees`
```json
{
  "_id": ObjectId,
  "dateTournee": ISODate,
  "responsableCollecteId": ObjectId,
  "chefEquipeId": ObjectId,
  "statut": "EN_COURS",
  "recolteIds": [ObjectId, ObjectId],
  "ressourcesAffectees": [
    { "ressourceId": ObjectId, "type": "TRACTEUR",
      "creneauDebut": ISODate, "creneauFin": ISODate }
  ],
  "avancement": 0.6,
  "quantiteTotaleRecoltee": 3400,
  "dateDebut": ISODate,
  "dateFin": null
}
```
- `ressourcesAffectees` **embarqué** : liste bornée (quelques ressources par
  tournée), toujours lue avec la tournée, mise à jour atomique en un seul
  `updateOne`.
- `recolteIds` : **référence** (array d'ObjectId) — la tournée est le point
  d'entrée naturel pour « qu'est-ce qui est prévu aujourd'hui », mais la
  donnée de référence reste `recoltes` pour éviter la duplication de son
  cycle de vie propre.
- **Index** : `{statut: 1, dateTournee: 1}` — composé réordonné (égalité sur
  `statut`, qui est le filtre réellement utilisé par `GET /tournees?statut=`,
  puis tri/plage sur `dateTournee` ; règle ESR, diapo 52 : *« Égalité, puis
  Sort, puis Range »* — l'ancien ordre `{dateTournee:1, statut:1}` ne servait
  pas une requête par statut seul, qui n'est pas préfixe) ; `{chefEquipeId:
  1}` ; `{"ressourcesAffectees.ressourceId": 1, dateTournee: 1}` — **index
  multikey** (diapo 14 : *« db.livres.createIndex({"auteurs._id": 1}) »*)
  servant le calendrier d'une ressource (voir §2.7) ; `{dateTournee: 1}` —
  index simple, pour « toutes les tournées d'une période sans filtre de
  statut » (voir ci-dessous), qui n'est pas un préfixe de `{statut:1,
  dateTournee:1}` et a donc besoin du sien. Justifié par la diapo 58 :
  `tournees` est une collection peu écrite (quelques créations/mises à jour
  par tournée) et beaucoup lue (écran « Tournées », calendriers) — le coût
  d'écriture d'un index supplémentaire est négligeable face au gain de
  lecture, contrairement à `recoltes`/`notifications` où chaque champ
  indexé a dû être justifié par une requête fréquente précise (diapo 51 :
  *« n'indexer que les champs utilisés par les requêtes fréquentes »*, mais
  ici la requête fréquente existe bel et bien).
- **Écran « Tournées »** (`GET /api/tournees?statut=&du=&au=`, RESPONSABLE_COLLECTE/
  RESPONSABLE_LOGISTIQUE/ADMINISTRATEUR) : `statut` (égalité) et `du`/`au`
  (plage sur `dateTournee`, bornes de journée calculées avec le fuseau fixe
  `FuseauMetier`). Avec `statut` : préfixe exact de `{statut:1,
  dateTournee:1}` (`TourneeRepository.findByStatutAndDateTourneeBetween`).
  Sans `statut` — cas jugé le plus fréquent de cet écran (« toutes les
  tournées de la période », indépendamment de leur avancement) — ce filtre
  ne peut pas utiliser ce composé en tête et s'appuie désormais sur l'index
  simple `{dateTournee: 1}` ci-dessus
  (`TourneeRepository.findByDateTourneeBetween`). La réponse
  (`TourneeDetailResponse`) est déjà enrichie côté serveur
  (`TourneeService.findAllDetaille`) : nom du chef d'équipe, et pour chaque
  récolte le nom du verger et de l'agriculteur — assemblés par **requêtes
  groupées** (`findAllById`, équivalent `$in`) sur `utilisateurs`,
  `recoltes`, `vergers` et `ressources`, un aller-retour par collection
  annexe et non un par tournée (évite le N+1). But : un seul appel
  HTTP depuis l'écran, qui n'a donc plus besoin d'ouvrir `GET /api/recoltes`
  (resté réservé à RESPONSABLE_COLLECTE/CHEF_EQUIPE/ADMINISTRATEUR) ni
  d'appeler séparément `/vergers`, `/utilisateurs` ou `/ressources`.
- **Modification d'une tournée `PLANIFIEE`** (`PUT /api/tournees/{id}`,
  RESPONSABLE_COLLECTE/ADMINISTRATEUR ; écran `/tournees/:id/modifier`) :
  la requête porte la composition voulue (chef, `recolteIds`, ressources),
  `TourneeService.modifier` en déduit les différences. Récolte ajoutée :
  doit être `VALIDEE`, passe `PLANIFIEE` (+ `tourneeId`) ; récolte retirée :
  redevient `VALIDEE`, `tourneeId` à `null` — les deux côtés de la
  référence (§2.5) restent cohérents. Ressource ajoutée : doit être
  disponible le jour de la tournée ; au moins une `BENNE`. La date n'est
  pas modifiable (elle remettrait en cause toutes les disponibilités).
  Pas de `@Transactional` : toutes les règles sont vérifiées **avant** la
  première écriture, une requête refusée ne modifie donc rien.
  L'agriculteur est notifié (`RECOLTE_PLANIFIEE` / `RECOLTE_RETIREE`).

### 2.7 `ressources`
```json
{
  "_id": ObjectId,
  "type": "TRACTEUR",
  "libelle": "Tracteur 3",
  "statut": "DISPONIBLE",
  "responsableLogistiqueId": ObjectId,
  "attributsSpecifiques": { "immatriculation": "..." }
}
```
- Une seule collection avec discriminant `type` (même logique que
  `utilisateurs`) : le calendrier logistique interroge « toutes les
  ressources disponibles à telle date », tous types confondus.
- **Pas de champ `disponibilites`** : un premier jet avait embarqué ici un
  tableau de créneaux, mais ce tableau grossit à chaque réservation sans
  jamais être purgé — exactement l'anti-patron du **tableau non borné**
  (diapo 13) — et dupliquait la même information que
  `tournees.ressourcesAffectees` (diapo 17 : *« chaque copie a un prix »*).
  Le calendrier d'une ressource (exigé par le sujet) est désormais
  **reconstruit par requête** sur `tournees`, seule source de vérité du
  planning (diapo 6 : *« les données lues ensemble sont stockées
  ensemble »* — ce planning est déjà lu avec la tournée) :
  `db.tournees.find({ "ressourcesAffectees.ressourceId": id }).sort({ dateTournee: 1 })`,
  servie par l'index multikey décrit en §2.6. Exposé par
  `GET /api/ressources/{id}/calendrier`.
- **Index** : `{type: 1, statut: 1}`.
- **Motif polymorphe** (diapo 19) : `attributsSpecifiques` porte les
  attributs de la sous-classe du diagramme, contrôlés côté serveur
  (`AttributsRessource`) puisque MongoDB ne contraint pas ce sous-document :

  | `type` | `attributsSpecifiques` |
  |---|---|
  | `OUVRIER` | `specialite` (facultatif) |
  | `TRACTEUR` | `immatriculation` (facultatif) |
  | `BENNE` | `capaciteKg` > 0, **obligatoire** (taux de remplissage du tableau de bord) |
  | `MATERIEL` | `nature` (filet, vibrateur…) et `quantiteDisponible` entier ≥ 1, obligatoires |

  Un attribut d'un autre type est refusé (400) : pas de `capaciteKg` sur un ouvrier.
- **Passage en maintenance / hors service** : toujours accepté (une panne
  ne se planifie pas), mais les tournées `PLANIFIEE`/`EN_COURS` à partir
  d'aujourd'hui qui contiennent encore la ressource sont renvoyées ; tous les
  responsables de collecte actifs et le chef d'équipe de chaque tournée sont
  notifiés (`RESSOURCE_INDISPONIBLE`). Une tournée `PLANIFIEE` ne peut plus
  être enregistrée tant qu'elle garde une ressource en panne
  (`TourneeService.modifier` refuse, 409) : l'écran Tournées signale ces
  tournées et propose « Remplacer la ressource ».
  Requête `{ "ressourcesAffectees.ressourceId": id, dateTournee: {$gte: aujourdhui} }` :
  égalité puis intervalle, servie dans l'ordre ESR par l'index
  `{ressourcesAffectees.ressourceId: 1, dateTournee: 1}`.
- `statut` (`DISPONIBLE`/`MAINTENANCE`/`INDISPONIBLE`) décrit uniquement
  l'**état physique** de la ressource. La disponibilité **pour une date
  donnée** n'est pas stockée (bug corrigé : l'ancien statut incluait
  `AFFECTE`, basculé par `TourneeService.planifier` et jamais reflété par
  date — une ressource mobilisée le 2/12 semblait alors indisponible pour
  *toutes* les dates, y compris le 10/12). Elle est désormais **calculée** :
  `GET /api/ressources/disponibles?date=...`,
  `GET /api/ressources/disponibilite?date=...` et
  `TourneeService.planifier`/`modifier` considèrent une ressource disponible le jour
  `D` si `statut = DISPONIBLE` **ET** si aucune tournée `PLANIFIEE` ou
  `EN_COURS` ce jour-là ne la contient dans `ressourcesAffectees` — requête
  à égalité sur `ressourcesAffectees.ressourceId` puis plage sur
  `[début de D, début de D+1)` sur `dateTournee`, donc servie par l'index
  multikey `{ressourcesAffectees.ressourceId: 1, dateTournee: 1}` déjà
  décrit en §2.6 (le filtre sur le statut de la tournée s'applique ensuite
  en mémoire, sur le petit résultat déjà borné par ressource + jour —
  aucun index supplémentaire créé pour ça). `terminer`/`annuler` n'ont plus
  besoin de « libérer » la ressource : la disponibilité se déduit
  automatiquement du nouveau statut de la tournée.
  - **Disponibilité de toutes les ressources à une date**
    (`GET /api/ressources/disponibilite?date=&tourneeExclue=` ; écran
    « Ressources » à la date choisie et écran « Planifier / Modifier une
    tournée » à la date de la tournée) : une requête **par ressource** (N+1)
    est remplacée par **une seule** requête sur les tournées occupantes du
    jour, `{statut: {$in: [PLANIFIEE, EN_COURS]}, dateTournee: {$gte: D,
    $lt: D+1}}` (`TourneeRepository.findOccupantesDuJour`) : égalité (`$in`)
    puis plage, préfixe exact de `{statut: 1, dateTournee: 1}` dans l'ordre
    ESR (diapo 52). Les ressources affectées sont ensuite rassemblées en
    mémoire (petit résultat : les tournées d'un seul jour). Chaque
    ressource est renvoyée avec `disponible` et un **motif** sinon (« En
    maintenance », « Déjà affectée à une autre tournée ce jour-là »…).
    `tourneeExclue` : en modification, les ressources de la tournée
    elle-même ne comptent pas comme prises. `findDisponibles` utilise la
    même requête.
  - **Granularité jour, pas créneau** : bien qu'`AffectationRessource`
    porte `creneauDebut`/`creneauFin`, la vérification de disponibilité
    ignore les créneaux et raisonne à la journée — une ressource mobilisée
    le matin est considérée indisponible toute la journée, pas seulement
    sur son créneau. Choix volontaire pour rester simple (le sujet ne
    demande pas de réservation à l'heure) ; à revoir si le besoin de
    plusieurs créneaux par jour sur une même ressource apparaît.
  - **Fuseau horaire unique** : les frontières « début/fin de journée »
    (et `dateTournee` elle-même) sont calculées avec un fuseau fixe
    (`Africa/Tunis`, voir `FuseauMetier`), pas `ZoneId.systemDefault()` —
    sinon la journée associée à une tournée dépendrait du fuseau de l'OS du
    serveur qui l'exécute, et changerait entre un poste de développement et
    le serveur Ubuntu de déploiement.
  - **Limitation connue (condition de course)** : il n'y a pas de verrou
    entre la vérification `estDisponible` et l'écriture de la tournée dans
    `TourneeService.planifier` — deux planifications concurrentes sur la
    même ressource/date pourraient en théorie passer toutes les deux la
    vérification avant que l'une des deux n'écrive (lecture-puis-écriture
    non atomique). Acceptée pour l'instant : un seul responsable de
    collecte planifie à la fois dans le périmètre actuel, donc pas de
    concurrence réelle. Solution possible si le besoin apparaît : une
    collection de réservations dédiée (`{ressourceId, jour}` par document)
    avec un **index unique** sur `{ressourceId: 1, jour: 1}`, qui ferait
    échouer au niveau base la deuxième écriture concurrente au lieu de
    s'appuyer sur une lecture applicative.

### 2.8 `pressoirs`
```json
{ "_id": ObjectId, "nom": "Pressoir Sfax Centre", "localisation": GeoJSON Point,
  "capaciteJournaliere": 5000, "responsablePressoirId": ObjectId }
```
Référentiel minuscule (quelques unités). La capacité d'un pressoir est
**journalière** (kg qu'il peut recevoir par jour) : elle ne diminue pas au fil
des réceptions, c'est le compteur du jour (`chargesPressoir`, §2.8 bis) qui
progresse. `capaciteJournaliere` est fixée par le référentiel à la création,
puis mise à jour par la donnée dynamique `capacite-pressoirs.json` (ex.
capacité réduite pendant une maintenance, 0 = fermé ce jour-là).
- **Migration** (`DatabaseBootstrap.migrerCapaciteJournalierePressoirs`) :
  l'ancien modèle (`capaciteTotale` + `capaciteDisponible` décrémentée) est
  converti par un `updateMany` avec `$rename` (capaciteTotale →
  capaciteJournaliere) et `$unset` (capaciteDisponible). Idempotente.
- **`responsablePressoirId`** : référence inverse du compte responsable
  (`utilisateurs.profil.pressoirId` → pressoir, `pressoirs.responsablePressoirId`
  → compte). Référence **dans les deux sens** parce que les deux lectures
  existent : le compte connecté retrouve son pressoir, l'écran Comptes voit
  quels pressoirs ont déjà un compte. `UtilisateurService` la tient à jour
  (création, changement de pressoir ou de rôle : l'ancien pressoir est libéré
  par un `updateOne` conditionnel sur `responsablePressoirId`) ;
  `DatabaseBootstrap.garantirUnCompteParPressoir` la rattrape au démarrage.
- **Index** : aucun nécessaire au-delà de `_id`.

### 2.8 bis `chargesPressoir`
```json
{ "_id": ObjectId, "pressoirId": "…", "jour": "2026-12-07", "poidsRecu": 350.0,
  "capaciteAnnoncee": 2000.0, "motifCapacite": "Maintenance d'une presse" }
```
`capaciteAnnoncee` / `motifCapacite` sont **facultatifs** : présents seulement
quand le responsable du pressoir a communiqué une capacité différente pour ce
jour (0 = fermé). Absents, c'est `pressoirs.capaciteJournaliere` (capacité
habituelle) qui s'applique.
- **Motif Computed** (pré-calcul) : la somme des poids reçus par un pressoir
  dans la journée est tenue à jour à chaque réception (`$inc`) au lieu d'être
  recalculée en sommant `receptionsPressoir` à chaque lecture. Lecture d'un
  seul document par pressoir pour l'écran, et surtout **contrôle atomique** :
  - **Pourquoi pas un simple champ dans `pressoirs`** : il faudrait le remettre
    à zéro chaque jour (tâche planifiée, risque d'oubli ou de course avec une
    réception à minuit). Un document par jour repart naturellement de zéro, et
    l'historique des charges est conservé.
  - **Pourquoi pas une agrégation sur `receptionsPressoir`** : un `$sum` lu
    puis comparé à la capacité laisse deux réceptions simultanées passer le
    contrôle toutes les deux. L'atomicité MongoDB porte sur **un** document :
    il faut que la condition et l'incrément visent le même.
- **Réservation** (`PressoirService.reserverCapacite`) :
  1. `updateOne({pressoirId, jour}, {$setOnInsert: {poidsRecu: 0}}, {upsert: true})`
     crée le compteur au premier passage de la journée. Si deux réceptions le
     créent en même temps, l'index unique fait échouer la seconde insertion
     (`DuplicateKeyException`, ignorée : le document existe).
  2. `findAndModify({pressoirId, jour, $expr: {$lte: [{$add: ["$poidsRecu", poids]}, {$ifNull: ["$capaciteAnnoncee", capaciteHabituelle]}]}}, {$inc: {poidsRecu: poids}}, {new: true})` :
     condition et incrément en une seule opération. La capacité du jour est
     lue **dans le même document** que le compteur (annoncée, sinon
     habituelle) : une annonce et une réception simultanées ne peuvent pas
     se croiser. Si la capacité serait dépassée, aucun document ne
     correspond, rien n'est modifié et la réception est refusée (409). Test
     de concurrence : 20 réservations de 100 kg en parallèle sur
     1 000 kg/jour → exactement 10 acceptées.
  3. Le document renvoyé (après incrément) indique si **cette** réception a
     franchi le seuil de 85 % : une seule réception le franchit, donc une
     seule alerte `PRESSOIR_PRESQUE_PLEIN` part vers les responsables de collecte.
- **Capacité communiquée** (`PressoirService.annoncerCapacite`) : upsert
  `{$set: {capaciteAnnoncee, motifCapacite}, $setOnInsert: {poidsRecu: 0}}`
  (ou `$unset` pour revenir à l'habituelle) sur le document du jour, pour
  aujourd'hui et les 14 jours suivants. **Pourquoi ici plutôt que dans
  `pressoirs`** : la capacité annoncée est propre à un jour, comme le
  compteur qu'elle borne ; la ranger à côté rend le contrôle atomique
  possible (règle d'or : ce qui est lu et écrit ensemble va ensemble), et
  l'import horaire de `capacite-pressoirs.json`, qui ne touche que
  `pressoirs.capaciteJournaliere`, ne l'écrase jamais. Une capacité inférieure
  au poids déjà reçu est acceptée (fermeture anticipée) : il ne reste plus de place.
- `jour` : date au fuseau métier Africa/Tunis, au format ISO `aaaa-mm-jj`
  (comparable et lisible ; une pesée à 00 h 30 compte pour le jour qui
  commence, pas pour la veille en UTC).
- **Index** : `{pressoirId: 1, jour: 1}` **unique** — sert l'upsert, le
  contrôle conditionnel (égalité sur les deux champs) et garantit un seul
  compteur par pressoir et par jour. La lecture de l'écran
  (`findByJourAndPressoirIdIn`) filtre `jour` par égalité et `pressoirId` par
  `$in` sur quelques pressoirs ; la collection reste minuscule (pressoirs ×
  jours de saison). Le planning d'un pressoir
  (`findPlanning` : `{pressoirId: égalité, jour: {$gte, $lte}}`, tri sur
  `jour`) suit la règle **ESR** sur le même index : égalité sur
  `pressoirId`, puis le tri et l'intervalle sur `jour` (deuxième champ de
  l'index), sans tri en mémoire.
- **Réconciliation** (`DatabaseBootstrap.reconstruireChargesPressoir`, au
  démarrage) : pipeline `$group` sur `receptionsPressoir` par (pressoirId,
  `$dateToString` au fuseau Africa/Tunis) avec `$sum` des poids, puis `$merge`
  dans `chargesPressoir` sur `{pressoirId, jour}` (`whenMatched` : pipeline
  `[{$set: {poidsRecu: "$$new.poidsRecu"}}]`, qui recalcule le compteur
  **sans effacer** la capacité annoncée — un `"replace"` la perdrait).
  Idempotente ; elle reconstruit les compteurs depuis la source de vérité
  (les réceptions) et répare un compteur qui aurait divergé. `$merge` exige
  l'index unique sur les champs de `on`, d'où son exécution après la création
  des index.

### 2.9 `receptionsPressoir`
```json
{
  "_id": ObjectId,
  "tourneeId": ObjectId,
  "pressoirId": ObjectId,
  "benneRessourceId": ObjectId,
  "poids": 850.5,
  "qualite": "EXTRA",
  "dateReception": ISODate,
  "responsablePressoirId": ObjectId
}
```
- **Index** : `{pressoirId: 1, dateReception: -1}` ; `{tourneeId: 1}`.
- **Validateur `$jsonSchema`** : `tourneeId`, `pressoirId`, `benneRessourceId`,
  `poids`, `qualite`, `dateReception` obligatoires ; `poids` strictement
  positif ; `qualite` restreinte à l'énumération `QualiteOlive`.
- **Règle « une pesée par benne et par tournée »**
  (`ReceptionPressoirService.enregistrer`) : `existsByTourneeIdAndBenneRessourceId`
  avant le décrément de capacité, servi par l'index `{tourneeId: 1}` (au plus
  quelques réceptions par tournée, la benne est filtrée parmi elles). Sans cette
  règle, une benne saisie deux fois serait comptée deux fois (capacité et
  historique faussés).
- **Écran Réceptions** : `GET /api/tournees/recevables` renvoie pour chaque
  tournée EN_COURS/TERMINEE ses bennes (`{id, libelle}`) et le `poidsAttendu`
  (somme des `quantiteRecoltee` si saisies, sinon `quantiteEstimee`). Les
  libellés et les quantités viennent de deux lectures groupées (`$in` sur
  `ressources` et `recoltes`), sans N+1. Le formulaire ne propose donc que les
  bennes de la tournée choisie qui n'ont pas encore été pesées.

### 2.10 `notifications`
```json
{
  "_id": ObjectId,
  "destinataireId": ObjectId,
  "typeEvenement": "RECOLTE_PLANIFIEE",
  "message": "...",
  "lue": false,
  "dateEnvoi": ISODate
}
```
- **Index** : `{destinataireId: 1, lue: 1}` (compteur non-lus) ;
  `{destinataireId: 1, dateEnvoi: -1}` (liste « mes notifications » triée par
  date — un simple `{destinataireId: 1}` existait auparavant mais était
  **redondant**, préfixe strict de ces deux composés, diapo 70 ; il a été
  supprimé et remplacé par ce second composé qui le couvre en préfixe tout en
  servant en plus le tri) ; **index TTL** `{dateEnvoi: 1}, expireAfterSeconds:
  7776000` (purge auto après 90 jours).
- **« Tout marquer comme lu »** (`PATCH /api/notifications/lues`, à
  l'ouverture de la cloche) : un seul `updateMany({destinataireId, lue:
  false}, {$set: {lue: true}})` (`@Update` sur `NotificationRepository`),
  servi par le composé `{destinataireId: 1, lue: 1}` — pas de lecture
  préalable des documents. Le destinataire vient du jeton, jamais d'un
  paramètre.
- **Événements et destinataires** (`typeEvenement`). Un message est stocké
  pour chaque destinataire ; quand il y en a plusieurs (responsables de
  collecte), ils sont écrits en un seul `insertMany`
  (`NotificationService.envoyerATous`). Le nom du verger est résolu à
  l'écriture (requête groupée), le message étant un texte figé.

  | `typeEvenement` | Déclencheur | Destinataire |
  |---|---|---|
  | `RECOLTE_DECLAREE` | `RecolteService.declarer` | responsables de collecte actifs |
  | `RECOLTE_ANNULEE` | `RecolteService.annuler` (par l'agriculteur) | responsables de collecte actifs |
  | `ALERTE_SIGNALEE` | `AlerteVergerService.signaler` | responsables de collecte actifs |
  | `DEMANDE_COMPTE` | `UtilisateurService.create` (inscription agriculteur), via `DemandeCompteCreeeEvent` | administrateurs actifs |
  | `RECOLTE_VALIDEE` | `RecolteService.valider` | agriculteur |
  | `RECOLTE_PLANIFIEE` | `TourneeService.planifier`, `modifier` (récolte ajoutée) | agriculteur |
  | `RECOLTE_RETIREE` | `TourneeService.modifier` (récolte retirée de la tournée) | agriculteur |
  | `RECOLTE_EN_COURS` | `TourneeService.demarrer` | agriculteur |
  | `RECOLTE_TERMINEE` | `TourneeService.terminer` | agriculteur |
  | `TOURNEE_ANNULEE` | `TourneeService.annuler` ; `modifier` (tournée confiée à un autre chef) | agriculteur ; chef d'équipe |
  | `TOURNEE_ASSIGNEE` | `TourneeService.planifier`, `modifier` (nouveau chef) | chef d'équipe |
  | `TOURNEE_MODIFIEE` | `TourneeService.modifier` (vergers ajoutés/retirés) | chef d'équipe |
  | `RESSOURCE_INDISPONIBLE` | `RessourceService.changerStatut` (maintenance / hors service, ressource encore affectée à des tournées à venir) | responsables de collecte actifs (tournées à corriger) ; chef d'équipe de chaque tournée concernée |
  | `CAPACITE_PRESSOIR` | `PressoirService.annoncerCapacite` (capacité d'un jour annoncée, fermeture ou retour à l'habituelle) | responsables de collecte actifs |
  | `PRESSOIR_PRESQUE_PLEIN` | `PressoirService.reserverCapacite` (la réception qui fait franchir 85 % de la capacité du jour) | responsables de collecte actifs |
  | `PROBLEME_TERRAIN` | `TourneeService.mettreAJourStatutVerger` (PROBLEME_SIGNALE, avec motif) | responsables de collecte actifs ; agriculteur du verger |
  | `REPRISE_RECOLTE` | `TourneeService.mettreAJourStatutVerger` (retour en EN_COURS_RECOLTE après un problème) | responsables de collecte actifs |
  | `INVITATION_RECOLTE` | `AlerteVergerService.inviterDeclaration` (alerte sans demande de récolte) | agriculteur |
  | `ALERTE_TRAITEE` | `AlerteVergerService.traiter` (TRAITEE/IGNOREE) | agriculteur |

  `DEMANDE_COMPTE` passe par un événement Spring (`DemandeCompteCreeeEvent`,
  écouté par `NotificationService`) : `NotificationService` dépend déjà de
  `UtilisateurService` pour choisir les destinataires, un appel direct en
  sens inverse créerait une dépendance circulaire.

  L'agriculteur n'est **pas** notifié de ses propres actions (déclaration,
  signalement) : il reçoit seulement un message éphémère à l'écran, qui
  n'est pas stocké dans cette collection.

### 2.11 `donneesMeteo` / `donneesCapteurMaturite`
```json
{ "_id": ObjectId, "vergerId": "…", "date": ISODate,
  "temperature": 21.5, "pluviometrieMm": 0.0, "humidite": 64 }
{ "_id": ObjectId, "vergerId": "…", "date": ISODate,
  "niveauMaturiteMesure": 0.82, "capteurId": "CAPT-ALIBEY-01" }
```
Déclarées comme **collections time series** MongoDB natives, toutes deux avec
`timeField: "date"`, `metaField: "vergerId"`, `granularity: "hours"`
(`@TimeSeries` sur les entités) :
```js
db.createCollection("donneesMeteo", {
  timeseries: { timeField: "date", metaField: "vergerId", granularity: "hours" }
})
```
- Justification : flux externe simulé à forte fréquence (III.2), c'est le
  cas d'usage exact des time series MongoDB — compression automatique,
  pas d'index manuel à gérer sur le temps, purge facile via TTL sur `date`.
- **Index** additionnel : `{metaField: 1, date: -1}` (auto-créé par Mongo).
- **Idempotence de l'import sans index unique** : MongoDB **n'autorise pas**
  d'index unique sur une collection time series (seul l'index automatique
  `{metaField, timeField}` existe, et il n'est pas unique). L'import
  (`DonneeExterneImportService`) ne peut donc pas compter sur la base pour
  rejeter un doublon à l'écriture — il doit le faire lui-même, *avant*
  d'insérer : `existsByVergerIdAndDate(vergerId, date)` interroge exactement
  les deux champs de cet index automatique (égalité sur le meta puis sur le
  temps), donc servi par l'index existant, sans scan. Un relevé déjà présent
  pour le même `vergerId` + `date` est compté « ignoré » (doublon) dans le
  journal, distinct d'un relevé rejeté (non conforme) — rejouer l'import ne
  duplique donc plus les mesures déjà importées.
- **Référence par nom + email de l'agriculteur, résolue à l'import** : le nom
  d'un verger n'est **pas unique entre agriculteurs** (deux agriculteurs
  peuvent nommer un verger « Oliveraie Nord »), donc `vergerNom` seul ne
  suffit pas comme clé naturelle. Les fichiers `meteo.json` et
  `capteurs-maturite.json` désignent le verger par la paire
  `(vergerNom, agriculteurEmail)` : `DonneeExterneImportService` résout
  d'abord l'agriculteur (`UtilisateurRepository.findByEmail`), puis le verger
  (`VergerRepository.findByNomAndAgriculteurId`) ; un email inconnu, un
  verger inconnu pour cet agriculteur, ou plusieurs vergers correspondants
  (nom dupliqué chez le même agriculteur) produisent un rejet journalisé,
  sans bloquer les autres relevés du fichier — même traitement élément par
  élément que les référentiels (3.3).
- **`dateDerniereMesureMaturite` : motif calculé (diapo 21)** : ajouté comme
  champ de `Verger`, mis à jour par `VergerService.appliquerMesureMaturite`
  en même temps que `niveauMaturite`, plutôt que recalculé à chaque lecture
  par une requête sur `donneesCapteurMaturite`. Justification : cette date
  est lue à chaque affichage de la liste des vergers et de la carte
  publique (potentiellement de nombreux vergers par écran), alors qu'elle
  n'est *écrite* qu'une fois par relevé capteur importé — le motif calculé
  évite une requête par verger à l'affichage (élimine le N+1 qui existait
  avant cette correction) au prix d'une dénormalisation que l'import tient
  à jour.
- **Rôle applicatif (pas seulement un flux stocké)** : avant ces
  modifications, ces deux collections étaient importées mais n'étaient lues
  par aucun écran. Elles pilotent désormais une donnée métier du verger :
  après l'import d'un relevé capteur, `VergerService.appliquerMesureMaturite`
  recalcule `Verger.niveauMaturite` (et `dateDerniereMesureMaturite`) à
  partir de la mesure la plus récente en base pour ce verger (pas seulement
  celles du fichier en cours, pour rattraper un import précédent resté
  incomplet), et fait passer le verger de `EN_ATTENTE` à `MATURITE_OPTIMALE`
  si le seuil est dépassé — seuil configurable
  (`oliveconnect.maturite.seuil-optimal`, 0,8 par défaut), même règle que
  `PATCH /vergers/{id}/maturite`, mais sans contrôle de propriété
  agriculteur (le job d'import n'a pas d'utilisateur connecté : exécution
  planifiée ou au démarrage).
- **Contrôle d'accès** : les endpoints de lecture
  (`GET /api/donnees-externes/{meteo|maturite}/{vergerId}...`) appellent
  `VergerService.findByIdVisible` avant d'interroger les données, qui
  applique le même contrôle de propriété qu'ailleurs dans l'application : un
  AGRICULTEUR ne peut lire les relevés que de ses propres vergers (403 sinon).
  Le panneau « Détail du verger » passe par ce même service.
- **Avertissement pluie : une requête pour toute la liste, pas une par
  récolte** : `DonneeExterneQueryService.vergersAvecPluieDernieres24h`
  prend l'ensemble des `vergerId` de la liste de récoltes à enrichir et
  renvoie en une seule requête (`vergerId IN (...)`, servie par l'index
  automatique `{metaField, timeField}` sur le préfixe `vergerId`) l'ensemble
  de ceux ayant une pluviométrie positive dans les dernières 24h ;
  `RecolteService.enrichir` teste simplement l'appartenance à cet ensemble
  pour chaque récolte, au lieu d'une requête par récolte.

### 2.12 `statistiquesAgregees`
Trois formes de documents dans une même collection (**motif polymorphe**),
distinguées par `type` ; `cibleId` = id du verger, id du pressoir ou `"GLOBAL"` :
```json
{ "type": "VERGER", "cibleId": "…", "periode": "2026-12", "calculeLe": ISODate,
  "quantiteRecoltee": 780, "quantiteEstimee": 800, "nbRecoltes": 2,
  "rendementMoyen": 390, "delaiMoyenCollecteHeures": 14.2 }
{ "type": "GLOBAL", "cibleId": "GLOBAL", "periode": "2026-12", "calculeLe": ISODate,
  "quantiteRecoltee": 5157.7, "quantiteEstimee": 1350, "nbRecoltes": 5,
  "delaiMoyenCollecteHeures": 2.4, "nbTourneesTerminees": 3,
  "poidsRecu": 1809, "nbBennes": 5, "tauxRemplissageBennes": 0.53,
  "repartitionQualite": { "EXTRA": 600, "COURANTE": 709, "LAMPANTE": 500 } }
{ "type": "PRESSOIR", "cibleId": "…", "periode": "2026-12", "calculeLe": ISODate,
  "poidsRecu": 1809, "nbBennes": 5, "tauxRemplissageBennes": 0.53,
  "repartitionQualite": { … }, "capaciteCumulee": 25200, "tauxUtilisationCapacite": 0.07 }
```
- **Vue matérialisée** (R7), **jamais** interrogée en agrégation live depuis
  l'UI — c'est la seule façon de garantir le seuil des 10 s du cahier des
  charges quand le volume de données brutes grossit en pleine saison.
- **Pourquoi une seule collection polymorphe** plutôt que trois : l'écran
  d'un mois lit tout ce qui concerne ce mois en **une** requête
  (`{periode}`), quel que soit le type ; les trois formes partagent la clé
  et le cycle de vie (recalculées ensemble).
- **Calcul d'un mois** (`StatistiqueAggregationService.recalculerPeriode`) :
  deux agrégations, chacune terminée par un **`$facet`** — la collection
  source n'est parcourue qu'une fois et plusieurs regroupements en sortent :
  - `recoltes` (`$match` TERMINEE du mois → `$lookup` vergers et tournées →
    `$facet {parVerger: $group par vergerId, global: $group null}`) ;
  - `receptionsPressoir` (`$match` du mois → `$lookup` benne → `$facet
    {global, parQualite, parPressoir, parPressoirQualite}`).
  Le `$match` vient en premier pour profiter des index et réduire le volume
  avant les `$lookup`. La capacité cumulée d'un pressoir somme, jour par jour,
  la capacité annoncée sinon habituelle (§2.8 bis). Chaque document est écrit
  par upsert sur sa clé, puis les documents du mois non réécrits sont
  supprimés (`calculeLe` antérieur) : l'écran ne voit jamais un mois vide
  pendant le calcul. Mois découpés au fuseau Africa/Tunis.
- **Fréquence** : toutes les 30 min, mois courant et mois précédent ; au
  démarrage, **rattrapage** de tous les mois depuis la première donnée (36 au
  plus) ; recalcul d'un mois à la demande par l'administrateur.
- **Index** : `{type: 1, cibleId: 1, periode: 1}` **unique** — sert l'upsert
  et la **tendance sur 6 mois** (`findTendance` : égalité sur `type` et
  `cibleId`, intervalle et tri sur `periode`, règle **ESR**) ; `{periode: 1}`
  — l'écran d'un mois interroge `periode` seul, qui n'est pas préfixe du
  composé (diapo 51).
- **Migration** : l'ancienne forme (`vergerId` + `GLOBAL_PRESSOIRS`, index
  `verger_periode_idx`) est supprimée au démarrage *avant* la création du
  nouvel index unique (ses documents y seraient en doublon sur `null`), puis
  recalculée par le rattrapage — possible parce que ce sont des données
  dérivées.

## 3. Clés de partitionnement (perspective sharding)

Le volume annoncé (quelques centaines d'agriculteurs, une centaine de
connexions simultanées) ne nécessite pas de sharding en production, mais le
cahier des charges demande d'en justifier le choix :

| Collection | Shard key candidate | Raison |
|---|---|---|
| `alertes` | `{vergerId: 1, dateSignalement: 1}` | co-localise les alertes d'un même verger, étale l'écriture par date en saison |
| `donneesMeteo` / `donneesCapteurMaturite` | `{metaField: 1, timeField: 1}` (shard key imposée par MongoDB pour les time series) | distribution naturelle par verger et par temps |
| `receptionsPressoir` | `{pressoirId: 1, dateReception: 1}` | peu de pressoirs, écriture répartie dans le temps |

Les autres collections (référentiels, `recoltes`, `tournees`,
`ressources`) restent non shardées : volumétrie trop faible pour en tirer un
bénéfice, et cela préserve les transactions multi-documents (sessions
causales) utilisées lors de la planification d'une tournée.
