# Plan — Fin de tournée : statuts verger/récolte, quantités, tableau de bord

Statut : **validé, pas encore appliqué**.

Contexte : à ce stade, `TourneeService.demarrer`/`mettreAJourAvancement`/`terminer`
appliquent déjà le contrôle d'accès CHEF_EQUIPE (voir tests `TourneeAccessControlTest`).
Il reste à faire suivre le statut du verger et les quantités récoltées par récolte,
et à vérifier l'impact sur le tableau de bord.

## 1. Statut du verger — logique à 3 branches

À la fin d'une tournée (`terminer`), pour chaque verger concerné par les récoltes qui
viennent d'être basculées en `TERMINEE` :

- rechercher les **autres** récoltes de ce verger (hors celles qu'on vient de terminer)
  dont le statut est `DEMANDEE`, `VALIDEE`, `PLANIFIEE` ou `EN_COURS` ;
- aucune → verger passe en `RECOLTE` ;
- au moins une `EN_COURS` → verger repasse/reste en `EN_COURS_RECOLTE` (une autre
  tournée est encore en train de collecter ce verger) ;
- sinon (il en reste, mais aucune active) → verger repasse en `EN_ATTENTE`.

Au démarrage d'une tournée (`demarrer`), chaque verger des récoltes démarrées passe en
`EN_COURS_RECOLTE`, sans nuance supplémentaire (pas de recherche d'autres récoltes à ce
stade — non demandé).

Implémentation :
- `RecolteRepository.findByVergerIdAndStatutIn(String vergerId, Collection<StatutRecolte> statuts)`
- `RecolteService.findActivesParVerger(String vergerId)` → récoltes avec statut dans
  `{DEMANDEE, VALIDEE, PLANIFIEE, EN_COURS}`.
- Dans `TourneeService.terminer` : d'abord terminer toutes les récoltes de la tournée
  (boucle existante), **puis** pour chaque `vergerId` distinct touché, appliquer la
  logique à 3 branches ci-dessus (l'ordre importe : il faut que les récoltes de la
  tournée en cours soient déjà en `TERMINEE` en base avant d'interroger les « autres
  récoltes actives », sinon elles se compteraient elles-mêmes).

Test à ajouter : verger avec récolte1 (tournée A, `EN_COURS`) et récolte2 (tournée B,
`EN_COURS`) — terminer la tournée A → le verger doit rester `EN_COURS_RECOLTE` (pas
`RECOLTE`), parce que récolte2/tournée B est encore active.

## 2. `@Transactional` sur `demarrer`/`terminer` — décision à prendre

**Problème** : les transactions MongoDB exigent un replica set ; l'embedded Mongo
(Flapdoodle) utilisé par tous les tests d'intégration sauf
`TourneePlanifierTransactionTest` est un `mongod` standalone qui les refuse. C'est pour
ça que `TourneePlanifierTransactionTest` bascule sur un vrai MongoDB via Testcontainers
et se désactive silencieusement sans Docker (`@Testcontainers(disabledWithoutDocker = true)`).

Si `@Transactional` est ajouté à `demarrer`/`terminer` :
- soit les tests existants (embedded Mongo) échouent avec une erreur Mongo
  (« Transaction numbers are only allowed on a replica set member or mongos ») ;
- soit on déplace ces tests vers le setup Testcontainers, et ils passent en « Skipped »
  dans tout environnement sans Docker — perte de toute la couverture 403/ownership
  ajoutée récemment, dans cet environnement précis.

**Argument de fond** : contrairement à `planifier` (où la disponibilité d'une ressource
est revérifiée *après* que la récolte ait été affectée et la notification envoyée — un
vrai déclencheur de rollback), `demarrer`/`terminer` sont conçus avec **toutes les
vérifications avant la première écriture** (propriété, statut, complétude des
quantités, appartenance des récolteId). Il ne reste aucun point d'échec métier pendant
la boucle d'écriture, seulement un risque infra générique déjà présent ailleurs dans le
code sans `@Transactional` (ex. `annuler()` boucle déjà sur plusieurs récoltes sans
transaction).

**Recommandation** : ne pas ajouter `@Transactional` à `demarrer`/`terminer`, garantir la
cohérence par la validation amont plutôt que par le rollback.

**Décision utilisateur attendue avant d'appliquer ce point** : valider cette
recommandation, ou demander l'option alternative (déplacer ces tests sous
Testcontainers, malgré la perte de couverture sans Docker).

## 3. Retrait de `PATCH /api/recoltes/{id}/terminer`

Vérifié : `frontend/src/app/core/services/recolte.service.ts` n'a pas de méthode
`terminer`, et aucun composant frontend n'appelle cette route (grep sur
`recolteService.` dans tout `frontend/src`).

Action : supprimer l'endpoint `@PatchMapping("/{id}/terminer")` de `RecolteController`.
**Conserver** `RecolteService.terminer(id, quantiteRecoltee)` (méthode de service),
réutilisée par `TourneeService.terminer`.

## 4. Tableau de bord

**Désalignement cron trouvé** : `docs/cours/RAPPORT_AVANCEMENT.md` documente « tourne
toutes les 30 min » pour le job `StatistiqueAggregationService`, mais
`backend/src/main/resources/application.yml` a
`oliveconnect.statistiques.cron: ${STATS_CRON:0 30 * * * *}`, qui déclenche **une fois
par heure** (à la minute 30), pas toutes les 30 minutes.

Action : corriger en `0 0,30 * * * *` (minute 0 et minute 30 de chaque heure = toutes
les 30 min), conforme à la documentation.

**Déclenchement après fin de tournée réussie** : injecter `StatistiqueAggregationService`
dans `TourneeService` et appeler `.recalculer()` à la fin de `terminer(...)`, après la
sauvegarde de la tournée. Justification (motif calculé, diapo 21 du cours) : la vue
reste une collection pré-calculée (jamais d'agrégation à la volée depuis l'UI), mais le
recalcul peut être déclenché soit par planning, soit par un événement pertinent — la fin
d'une tournée est l'événement qui rend les chiffres existants obsolètes.

**Calcul du taux de remplissage des bennes** (`recalculerTauxRemplissageBennesGlobal`,
pour mémoire, pas de changement demandé ici) : pour chaque `ReceptionPressoir`, `$lookup`
vers `ressources` sur `benneRessourceId`, puis
`tauxRemplissage = poids / benneDoc.attributsSpecifiques.capaciteKg` (ignoré si capacité
absente/nulle) ; puis `$group` global avec `$avg` sur tous ces ratios. Données
nécessaires : `ReceptionPressoir.poids` de chaque réception, et
`Ressource.attributsSpecifiques.capaciteKg` renseigné pour chaque benne concernée.
Point notable (non demandé, juste signalé) : ce calcul n'est pas filtré par période — il
moyenne sur l'historique complet des réceptions à chaque exécution, quelle que soit la
période visée.

## Autres éléments du plan déjà validés (rappel, hors points 1-4)

- DTOs `QuantiteRecolteeDto(recolteId, @Positive quantiteRecoltee)` et
  `TerminerTourneeRequest(@NotEmpty @Valid List<QuantiteRecolteeDto> quantites)`.
- `AvancementRequest` gagne un champ optionnel `quantites` (même forme), consommé par
  une nouvelle méthode `RecolteService.enregistrerQuantitePartielle(id, quantite)` (ne
  touche pas le statut, saisie progressive non obligatoire).
- `TourneeService.terminer` : vérifie l'accès chef, vérifie que la tournée est
  `EN_COURS`, vérifie que chaque `recolteId` de la requête appartient à la tournée,
  vérifie qu'une quantité est fournie pour **chaque** récolte de la tournée (sinon 400
  via `RequeteInvalideException`), termine chaque récolte
  (`RecolteService.terminer`), applique la logique verger du point 1, recalcule
  `quantiteTotaleRecoltee` comme somme des quantités fournies.
- `PATCH /{id}/terminer` (tournée) accepte désormais `@Valid @RequestBody TerminerTourneeRequest`.
- Tests : correction de `terminer_chefNonProprietaire_403` (doit envoyer un corps JSON
  valide, sinon la validation du corps renvoie 400 avant d'atteindre le contrôle de
  propriété) ; nouveau fichier `TourneeTerminerTest.java` (démarrage → verger
  `EN_COURS_RECOLTE` ; fin → récoltes `TERMINEE` avec quantités, verger `RECOLTE`, total
  correct ; fin avec `quantites: []` → 400 ; verger à deux récoltes/deux tournées → voir
  point 1).
- Frontend « Mes tournées » : la liste « Récoltes » déjà affichée (verger, agriculteur,
  quantité estimée) reçoit, pour les tournées `EN_COURS`, un champ « Quantité récoltée »
  par ligne — un `FormGroup` dynamique par tournée (un contrôle par récolte), construit
  au chargement. Ces valeurs sont envoyées (optionnelles, non nulles/positives
  seulement) avec chaque « Mettre à jour » l'avancement. Au clic sur « Terminer la
  tournée » : validation stricte (obligatoire + `> 0`) de ces mêmes contrôles ; si ok,
  envoi de `{ quantites: [...] }` à `PATCH /terminer`.
- Ne pas toucher à l'endpoint direct `PATCH /api/recoltes/{id}/demarrer` (hors
  périmètre) ni à `annuler` (pas concerné, une tournée annulée n'a jamais démarré).

## Prochaine étape

Attendre la décision sur le point 2, puis implémenter 1, 3, 4 (avec le choix retenu
pour 2) + le reste du plan ci-dessus, puis `mvn test` et `ng build`.
