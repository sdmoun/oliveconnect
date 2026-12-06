# Règles de transformation — du diagramme de classes au schéma NoSQL

Ces règles expliquent, pour chaque décision prise dans
[02-schema-nosql.md](02-schema-nosql.md), *pourquoi* elle découle du
diagramme de classes de [01-diagramme-classes.md](01-diagramme-classes.md).
Elles servent de grille de lecture reproductible pour le rapport.

## R1 — Une classe racine (agrégat) → une collection
Toute classe qui possède un cycle de vie autonome et est l'entrée d'un cas
d'utilisation (`Verger`, `AlerteVerger`, `Recolte`, `Tournee`, `Ressource`,
`Pressoir`, `ReceptionPressoir`, `Notification`, `Utilisateur`) devient une
collection racine.

## R2 — Composition à cardinalité bornée et cycle de vie partagé → embarquement
Si `A *-- B` (composition UML) et que :
- `B` n'est jamais consultée indépendamment de `A`,
- le nombre d'instances de `B` par `A` reste petit et borné,

alors `B` est intégrée comme sous-document (ou tableau de sous-documents)
dans `A`.

Contre-exemple : `Verger *-- Parcelle` est bien une composition, mais **non
bornée** (un verger peut compter des centaines de parcelles, cas
« un-à-plusieurs » du cours, diapo 9) : la deuxième condition échoue, R2 ne
s'applique pas et c'est R3 qui prend le relais (collection `parcelles`,
`vergerId` dans chaque parcelle). Le cours le dit pour la composition :
*« Imbriquer : la partie n'existe pas sans le tout — à vérifier : nombre de
parties borné ? »* (diapo 18).
Exemple : `AffectationRessource` (classe-association `Tournee`↔`Ressource`) → tableau
`ressourcesAffectees` embarqué dans `tournees`.

## R3 — Association avec cycle de vie indépendant ou forte volumétrie → référence
Si l'une des classes associées :
- est modifiée/consultée indépendamment de l'autre (ex. l'agriculteur
  modifie sa `Recolte` avant planification), ou
- a un volume d'écriture propre et élevé (ex. `AlerteVerger`),

alors l'association devient une **référence** (`ObjectId`) plutôt qu'un
embarquement, pour éviter de réécrire/grossir sans borne le document parent.
Exemples : `Verger → AlerteVerger`, `Verger *-- Parcelle` (composition non
bornée, voir le contre-exemple de R2), `Tournee → Recolte` (tableau de
références), `Pressoir → ReceptionPressoir`.

Côté où placer la référence : dans un un-à-plusieurs, **l'id du parent dans
chaque enfant** (`parcelles.vergerId`, `alertes.vergerId`) plutôt qu'un
tableau d'ids dans le parent, qui grossirait sans borne lui aussi.

## R4 — Référence fréquemment lue en même temps que son origine → dénormalisation partielle
Quand une référence (R3) est systématiquement affichée avec quelques
attributs de la classe référencée (ex. nom et localisation du verger sur la
carte des alertes), on duplique un **instantané en lecture seule** de ces
attributs dans le document source (`vergerSnapshot` dans `alertes`,
`variete.nom` dans `parcelles`). Ce choix accepte un surcoût d'écriture (mise
à jour à répercuter si la source change rarement) contre un gain de lecture
indispensable pour tenir le seuil de performance de 10 s.

## R5 — Hiérarchie d'héritage → collection unique avec discriminant
Toute hiérarchie UML (`Utilisateur` → 6 sous-classes, `Ressource` → 4
sous-classes) se traduit par **une seule collection**, un champ
discriminant (`role`, `type`) et un sous-document `profil` /
`attributsSpecifiques` portant les attributs propres à la sous-classe.
Raison : les requêtes transverses (authentification par email, présélection
de « toute ressource dont le statut physique est DISPONIBLE », avant le
filtrage par date décrit en §2.7) doivent rester des requêtes à une seule
collection ; répartir par sous-classe imposerait un scatter-gather
applicatif pour ces cas d'usage très fréquents.

## R6 — Association *-* → tableau de références côté agrégat « point d'entrée »
`Tournee ↔ Ressource` (via `AffectationRessource`) et `Tournee ↔ Recolte`
sont des associations many-to-many. On stocke le tableau de références (ou
de sous-documents d'affectation) du côté de la classe qui constitue le point
d'entrée naturel des requêtes : `Tournee`, car les cas d'usage (« planning du
jour », « ressources mobilisées ») partent toujours de la tournée.

Corollaire : `tournees.ressourcesAffectees` est la **seule** source de
vérité du planning d'une ressource. Un calendrier par ressource n'est pas
stocké en plus côté `Ressource` — ce serait dupliquer la même information
dans deux collections (diapo 17 : *« chaque copie a un prix »*) et créer un
tableau qui grossit sans jamais être purgé, l'anti-patron de la diapo 13. Le
calendrier d'une ressource est au contraire **reconstruit** par une requête
sur `tournees`, filtrée par `"ressourcesAffectees.ressourceId"` et triée par
`dateTournee`, servie par un index multikey dédié (motif de la diapo 14,
« référence étendue » côté tableau).

## R7 — Agrégations coûteuses et seuil de performance → vue matérialisée
Le cahier des charges impose qu'une consultation ne dépasse pas 10 s. Pour
toute donnée du diagramme qui est un **résultat calculé** par agrégation sur
plusieurs collections (`StatistiqueAgregee`, dérivée de `Recolte` +
`Tournee` + `ReceptionPressoir`), on ne modélise pas de requête
d'agrégation à la volée : la classe devient une collection distincte,
remplie par un job planifié (agrégations `$match` → `$lookup` → `$facet`
avec des `$group`, résultats écrits par upsert). Le tableau de bord lit
uniquement cette collection pré-calculée. Ses trois formes de documents
(verger, pressoir, global) suivent le motif polymorphe (schéma §2.12).

## R8 — Flux externes à très forte fréquence → collections time series
`DonneeMeteo` et `DonneeCapteurMaturite` proviennent de systèmes externes
simulés (III.2 du sujet) et croissent en continu pendant la récolte. Toute
classe de ce profil (horodatée, méta-attachée à une entité métier,
volumétrie élevée) devient une **collection time series** MongoDB
(`timeField`/`metaField`) plutôt qu'une collection documentaire classique.

## R9 — Entrée pilotée par l'utilisateur et volatile → TTL
`Notification` a une durée de vie fonctionnelle courte et un volume
d'écriture élevé sans valeur archivistique. Elle est modélisée comme
collection classique mais avec un **index TTL** sur sa date de création —
règle appliquée à toute classe du diagramme qualifiée de « volatile » dans
sa description.

## R10 — Énumérations UML → chaînes validées, pas de collection
Les `<<enumeration>>` du diagramme (`StatutRecolte`, `TypeAlerte`, etc.) ne
deviennent jamais des collections séparées : ce sont des champs `String`
contraints par une validation de schéma MongoDB (`$jsonSchema` / `enum`) au
niveau de la collection qui les porte, et par l'énumération Java côté
`Entity` Spring Data. Concrètement (diapo 5 et 35 : *« un validateur
$jsonSchema peut imposer une structure minimale à chaque écriture »*),
`SchemaValidationConfig` applique au démarrage un validateur
`validationAction: "error"` sur `recoltes`, `receptionsPressoir` et
`vergers` — champs obligatoires, `enum` des statuts/types, `poids`/
`quantiteEstimee` positifs, `localisation` validée comme GeoJSON. Ce
validateur protège l'intégrité même pour une écriture qui contournerait la
couche Service (import de flux externes, section III.2).

## R11 — Un index se justifie par une requête réelle, sinon il se supprime
Tout index déclaré doit correspondre à une méthode de repository
effectivement appelée par un Service ; sinon il coûte à chaque écriture sans
bénéfice (diapo 58 : *« un index n'est jamais gratuit »*) et se supprime,
avec la méthode de requête morte qui l'accompagne. Un index simple qui n'est
que le **préfixe** d'un index composé existant est lui aussi supprimé
(diapo 70, Exercice C) : il n'apporte rien que le composé ne couvre déjà. À
l'inverse, un index composé doit respecter la règle **ESR** — Égalité, puis
Sort, puis Range (diapo 52) — sous peine de ne pas servir une requête dont le
filtre n'est pas en tête du composé.

## Tableau récapitulatif

| Relation UML | Règle | Résultat MongoDB |
|---|---|---|
| `Utilisateur` ◁— 6 sous-classes | R5 | 1 collection `utilisateurs` + discriminant `role` |
| `Verger *-- Parcelle` | R3 (composition non bornée) | collection `parcelles` + `vergerId` dans chaque parcelle |
| `Parcelle --> VarieteOlive` | R3 + R4 | référence + snapshot dénormalisé |
| `Verger --> AlerteVerger` | R3 + R4 | référence + `vergerSnapshot` |
| `Agriculteur --> Recolte` | R3 | référence simple |
| `Tournee --> Recolte` | R3 + R6 | tableau de références côté `Tournee` |
| `Tournee *-- AffectationRessource --> Ressource` | R2 + R6 | sous-documents embarqués dans `tournees` |
| `Ressource` ◁— 4 sous-classes | R5 | 1 collection `ressources` + discriminant `type` |
| `Pressoir --> ReceptionPressoir` | R3 | référence simple |
| `Utilisateur --> Notification` | R3 + R9 | référence + index TTL |
| `Verger --> DonneeMeteo` / `DonneeCapteurMaturite` | R8 | collections time series |
| `Verger --> StatistiqueAgregee` | R7 | vue matérialisée (job planifié) |
| Toutes les `<<enumeration>>` | R10 | champs `String` validés |
