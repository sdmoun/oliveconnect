# Rapport — la base NoSQL d'OliveConnect

Ce rapport explique **chaque choix** de la base MongoDB d'OliveConnect, du
diagramme de classes jusqu'aux index, et le **prouve par des mesures**. Il
s'appuie sur le cours *Chapitre III — Big Data et NoSQL* (méthode en quatre
étapes, imbriquer ou référencer, motifs, index, règle ESR, `explain`).

Les documents de référence restent ceux de `docs/conception/` : ce rapport en
fait la synthèse et ajoute les chiffres.

| Document | Contenu |
|---|---|
| [01-diagramme-classes.md](01-diagramme-classes.md) | diagramme de classes complet (attributs, énumérations) |
| [02-schema-nosql.md](02-schema-nosql.md) | schéma détaillé, collection par collection |
| [03-regles-transformation.md](03-regles-transformation.md) | règles R1 à R11 |
| [04-api-persistance.md](04-api-persistance.md) | Spring Data MongoDB, liste des endpoints |
| [mesures/](mesures/) | scripts et résultats des mesures de ce rapport |

**D'où viennent les chiffres.** Deux natures, toujours signalées :

- **estimé** : volumes et fréquences déduits du sujet (« plusieurs centaines
  d'agriculteurs », « une centaine de connexions simultanées ») et
  d'hypothèses écrites en §3 ;
- **mesuré** : obtenu avec `explain("executionStats")` et un chronomètre sur
  une base générée à ces volumes (protocole en §7.1, reproductible).

---

## Sommaire

1. [Pourquoi MongoDB](#1-pourquoi-mongodb)
2. [La démarche : la méthode en quatre étapes (query-driven)](#2-la-démarche--la-méthode-en-quatre-étapes-query-driven)
3. [Étape 1 — Entités et relations : le diagramme de classes](#3-étape-1--entités-et-relations--le-diagramme-de-classes)
4. [Étape 2 — Cas d'utilisation, requêtes et volumes estimés](#4-étape-2--cas-dutilisation-requêtes-et-volumes-estimés)
5. [Étape 3 — Imbriquer ou référencer : les règles de transformation](#5-étape-3--imbriquer-ou-référencer--les-règles-de-transformation)
6. [Structure des collections et motifs de conception](#6-structure-des-collections-et-motifs-de-conception)
7. [Étape 4 — Contrôle : les index, mesurés avec et sans](#7-étape-4--contrôle--les-index-mesurés-avec-et-sans)
8. [Requêtes précalculées et optimisation du stockage](#8-requêtes-précalculées-et-optimisation-du-stockage)
9. [Réplication et sharding](#9-réplication-et-sharding)
10. [Exemples de requêtes : mongosh et Spring Data](#10-exemples-de-requêtes--mongosh-et-spring-data)
11. [Limites et améliorations](#11-limites-et-améliorations)

---

## 1. Pourquoi MongoDB

Le sujet (I.1) justifie le NoSQL par la croissance rapide des données en
saison : relevés de maturité, météo, tournées, pesées. MongoDB, base
**orientée documents**, répond à chacun des besoins du projet avec un outil
natif, sans composant supplémentaire :

| Besoin du sujet | Réponse MongoDB | Où dans le projet |
|---|---|---|
| Données hétérogènes (6 rôles, 4 types de ressources) | documents de structure variable dans une même collection (motif polymorphe) | `utilisateurs`, `ressources`, `statistiquesAgregees` |
| Carte interactive, recherche de proximité | index `2dsphere` et opérateur `$nearSphere` | `vergers`, `alertes` |
| Flux météo et capteurs à forte fréquence | collections **time series** (regroupement automatique en buckets) | `donneesMeteo`, `donneesCapteurMaturite` |
| Notifications volatiles | index **TTL** (suppression automatique) | `notifications` |
| Tableau de bord « calculé par agrégation sur les données massives » | pipeline d'agrégation (`$match`, `$lookup`, `$facet`, `$group`) | `statistiquesAgregees` |
| Contrôle de capacité sans double réservation | mise à jour **atomique** d'un document (`findAndModify`) | `chargesPressoir` |
| API Spring Boot avec couche DAO Spring Data (exigé en IV.1) | Spring Data MongoDB : repositories dérivés, `@Query`, `MongoTemplate` | tous les `*Repository` |

---

## 2. La démarche : la méthode en quatre étapes (query-driven)

En relationnel, on modélise d'abord les données (normalisation), puis on écrit
les requêtes. En NoSQL orienté documents, c'est l'inverse : **on part des
requêtes**. Le cours le résume : *« Le diagramme donne les cardinalités ; ce
sont les requêtes qui tranchent »* (diapo 18). C'est ce qu'on appelle une
conception **pilotée par les requêtes** (*query-driven design*).

La méthode du cours (diapo 25), appliquée à OliveConnect :

| Étape | Question du cours | Réponse pour OliveConnect | Section |
|---|---|---|---|
| 1. Entités | Quelles entités, quelles relations, quelles cardinalités ? | 26 classes (hors énumérations), 3 hiérarchies d'héritage | §3 |
| 2. Requêtes | Quelles lectures et écritures, à quelle fréquence ? | 20 requêtes fréquentes, fréquences et volumes estimés | §4 |
| 3. Choix | Imbriquer ou référencer, relation par relation ? | 14 collections, règles R1 à R11 | §5, §6 |
| 4. Contrôle | Chaque requête est-elle servie en une lecture ? Taille et croissance maîtrisées ? | 27 index (hors `_id`) ; les 20 requêtes fréquentes mesurées avec et sans index | §7 |

---

## 3. Étape 1 — Entités et relations : le diagramme de classes

Diagramme centré sur les **relations** (attributs et énumérations complets dans
[01-diagramme-classes.md](01-diagramme-classes.md)) :

```mermaid
classDiagram
    direction LR
    class Utilisateur {
      <<abstract>>
      +email
      +role
      +statutCompte
    }
    class Agriculteur
    class ResponsableCollecte
    class ChefEquipeRecolte
    class ResponsableLogistique
    class ResponsablePressoir
    class Administrateur
    Utilisateur <|-- Agriculteur
    Utilisateur <|-- ResponsableCollecte
    Utilisateur <|-- ChefEquipeRecolte
    Utilisateur <|-- ResponsableLogistique
    Utilisateur <|-- ResponsablePressoir
    Utilisateur <|-- Administrateur

    class Verger {
      +localisation
      +statut
      +niveauMaturite
    }
    class Parcelle {
      +superficie
      +nombreArbres
    }
    class VarieteOlive {
      +nom
      +typeHuile
    }
    class AlerteVerger {
      +type
      +statut
      +geolocalisation
    }
    class Recolte {
      +type
      +statut
      +dateSouhaitee
      +quantiteEstimee
    }
    class Tournee {
      +dateTournee
      +statut
      +avancement
    }
    class AffectationRessource {
      +creneauDebut
      +creneauFin
    }
    class Ressource {
      <<abstract>>
      +type
      +statut
    }
    class Pressoir {
      +capaciteJournaliere
    }
    class ChargePressoir {
      +jour
      +poidsRecu
      +capaciteAnnoncee
    }
    class ReceptionPressoir {
      +poids
      +qualite
      +dateReception
    }
    class Notification {
      +typeEvenement
      +lue
      +dateEnvoi
    }
    class DonneeMeteo {
      +date
      +temperature
      +pluviometrieMm
    }
    class DonneeCapteurMaturite {
      +date
      +niveauMaturiteMesure
    }
    class StatistiqueAgregee {
      +type
      +cibleId
      +periode
    }
    Ressource <|-- Ouvrier
    Ressource <|-- Tracteur
    Ressource <|-- Benne
    Ressource <|-- Materiel

    Agriculteur "1" --> "0..*" Verger : possède
    Verger "1" *-- "1..*" Parcelle : compose
    Parcelle "0..*" --> "1" VarieteOlive : plantée en
    Verger "1" --> "0..*" AlerteVerger : fait l'objet de
    Agriculteur "1" --> "0..*" AlerteVerger : signale
    Agriculteur "1" --> "0..*" Recolte : déclare
    Verger "1" --> "0..*" Recolte : concerne
    ResponsableCollecte "1" --> "0..*" Tournee : planifie
    ChefEquipeRecolte "1" --> "0..*" Tournee : supervise
    Tournee "1" --> "1..*" Recolte : regroupe
    Tournee "1" *-- "0..*" AffectationRessource : mobilise
    AffectationRessource "0..*" --> "1" Ressource : concerne
    ResponsablePressoir "1" --> "1" Pressoir : gère
    Pressoir "1" --> "0..*" ChargePressoir : charge du jour
    Pressoir "1" --> "0..*" ReceptionPressoir : enregistre
    Tournee "1" --> "0..*" ReceptionPressoir : livre
    Utilisateur "1" --> "0..*" Notification : reçoit
    Verger "1" --> "0..*" DonneeMeteo : expose
    Verger "1" --> "0..*" DonneeCapteurMaturite : expose
    Verger "1" --> "0..*" StatistiqueAgregee : agrège
    Pressoir "1" --> "0..*" StatistiqueAgregee : agrège
```

**Lecture du diagramme, du point de vue de la base :**

- **Trois hiérarchies d'héritage** : `Utilisateur` (6 rôles), `Ressource`
  (4 types) et, sans sous-classes dessinées, `StatistiqueAgregee` (3 formes :
  verger, pressoir, global). Elles deviennent chacune **une** collection avec
  un champ discriminant (motif polymorphe, §6.2).
- **Deux compositions** (`*--`), c'est-à-dire des parties qui n'existent pas
  sans leur tout : `Verger *-- Parcelle` et `Tournee *-- AffectationRessource`.
  Le cours propose de les imbriquer par défaut… mais une seule le sera, à
  cause de la taille (§5.1).
- **Des associations `1 → 0..*`** partout ailleurs. La question décisive pour
  chacune est : *combien d'éléments du côté `0..*`, et grandit-il sans fin ?*
  On y répond à l'étape 2.
- **Une association `1 → 1`** : `ResponsablePressoir → Pressoir` (« chaque
  pressoir a son compte »), garantie par un index unique partiel (§7.6).

---

## 4. Étape 2 — Cas d'utilisation, requêtes et volumes estimés

### 4.1 Hypothèses de volume (estimées)

Le sujet donne « plusieurs centaines d'agriculteurs » et « une centaine de
connexions simultanées en période de récolte ». Hypothèses retenues pour une
coopérative de la région de Sfax, saison de récolte d'octobre à fin janvier
(**120 jours**) :

| Donnée | Hypothèse | Par saison | Historique 5 saisons (base de mesure) |
|---|---|---|---|
| Comptes | 800 agriculteurs + 40 personnels (10 resp. collecte, 15 chefs, 5 logistique, 5 pressoir, 5 admin) | — | 840 |
| Vergers | 2 par agriculteur | — | 1 600 |
| Parcelles | 4 en moyenne (2 à 8), jusqu'à des **centaines** pour un grand domaine | — | 6 684 |
| Récoltes | 2 déclarations par verger et par saison | 3 200 | 16 000 |
| Tournées | environ 4 récoltes par tournée | ~ 700 | 3 463 |
| Réceptions au pressoir | 2 bennes par tournée terminée | ~ 1 300 | 6 596 |
| Alertes | 3 signalements par verger et par saison | 4 800 | 24 000 |
| Notifications | ~ 14 par récolte (déclaration envoyée aux 10 resp. collecte, puis 4 messages à l'agriculteur) | ~ 45 000 | 225 000 **sans** TTL ; ~ 11 000 à 35 000 **avec** TTL 90 j |
| Météo | 1 relevé par heure et par verger = 38 400 / jour | 4,6 millions | 1 152 000 (30 jours mesurés) |
| Capteurs de maturité | 4 relevés par jour et par verger = 6 400 / jour | 768 000 | (non mesuré, même structure que la météo) |
| Charges des pressoirs | 5 pressoirs × 1 document par jour | 600 | 3 000 |
| Statistiques | (~ 800 vergers actifs + 5 pressoirs + 1 global) par mois | ~ 9 700 / an | 29 016 (36 mois) |

### 4.2 Cas d'utilisation et requêtes les plus fréquentes

Chaque écran déclenche une requête précise du code. Fréquences **estimées**
pour une journée de pleine saison (8 h d'activité) :

| # | Cas d'utilisation (acteur) | Requête du code | Fréquence / jour (estimée) | Calcul |
|---|---|---|---|---|
| A | Compteur de la cloche de notifications (tous) | `NotificationRepository.countByDestinataireIdAndLueFalse` | **~ 96 000** | 100 connectés × 1 appel / 30 s (`INTERVALLE_RAFRAICHISSEMENT_MS`) × 8 h |
| B | Import météo (système externe) | insertion + `existsByVergerIdAndDate` | 38 400 écritures | 1 600 vergers × 24 h |
| C | Mes vergers / mes récoltes / mes signalements (agriculteur) | `findByAgriculteurId` (3 collections) | ~ 1 500 chacune | 300 agriculteurs actifs × 5 |
| D | Connexion (tous) | `UtilisateurRepository.findByEmail` | ~ 600 | 300 utilisateurs × 2 |
| E | Tournées d'une période, tournées du jour (collecte, chef, logistique) | `findByDateTourneeBetween`, `findOccupantesDuJour` | ~ 600 | 30 personnels × 20 |
| F | Carte des vergers (visiteur, agriculteur, collecte) | `findByLocalisationNear` | ~ 500 | visiteurs + agriculteurs |
| G | File de planification, file des alertes (resp. collecte) | `findByStatutOrderByDateSouhaiteeAsc`, `findByStatutInOrderByDateSignalementDesc` | ~ 300 chacune | 10 resp. × 30 |
| H | Détail d'un verger : dernière mesure météo (tous) | `findTopByVergerIdOrderByDateDesc` | ~ 300 | — |
| I | Réceptions et charge du jour (resp. pressoir) | `findByPressoirIdOrderByDateReceptionDesc`, `findByPressoirIdAndJour` | ~ 250 à 300 | 5 resp. × 50 + 1 par pesée |
| J | Calendrier et disponibilité des ressources (logistique, planification) | `findByRessourcesAffecteesRessourceId…` | ~ 400 | 5 resp. × 30 + 30 tournées × 8 ressources |
| K | Tableau de bord, tendance 6 mois (collecte, pressoir, admin) | `findByPeriode`, `findTendance` | ~ 200 | 20 personnes × 10 |
| L | Une pesée par benne (resp. pressoir) | `existsByTourneeIdAndBenneRessourceId` | ~ 60 | 1 par benne livrée |

**Ce que ce tableau change dans la conception :**

- **La requête la plus fréquente n'est pas celle qu'on imagine** : c'est le
  compteur de notifications (A), 160 fois plus fréquent que la connexion. Son
  index est le plus rentable de la base (§7.3).
- **L'écriture la plus massive vient d'un système externe** (B) : 38 400
  relevés par jour. Elle impose une collection spécialisée (time series, §6.4).
- Les lectures « mes … » (C) sont toutes de la forme *« les documents d'un
  propriétaire »* : on leur donne un index sur la référence au propriétaire.

### 4.3 Borné ou non borné : la question qui décide de l'imbrication

Le cours range parmi les quatre erreurs fréquentes les **tableaux non bornés**
(diapo 27 : *« l'enfant grandit sans fin, il faut le référencer »*). Pour
chaque relation `1 → 0..*`, on estime donc la taille maximale du côté
« plusieurs » :

| Relation | Taille estimée côté « plusieurs » | Borné ? | Conséquence |
|---|---|---|---|
| `Tournee *-- AffectationRessource` | 5 à 8 ressources, jamais plus d'une équipe | **oui** | imbriquer |
| `Tournee → Recolte` | ~ 4 récoltes, au plus une dizaine par jour | **oui** | tableau d'identifiants dans la tournée |
| `Verger *-- Parcelle` | 4 en moyenne, mais **des centaines** pour un grand domaine | **non** | référencer (`vergerId` dans la parcelle) |
| `Verger → AlerteVerger` | 3 par saison, cumulées sans limite d'année en année | **non** | référencer |
| `Pressoir → ReceptionPressoir` | ~ 260 par pressoir et par saison, cumulées | **non** | référencer |
| `Pressoir → ChargePressoir` | 1 par jour, sans fin | **non** | référencer (1 document par jour) |
| `Utilisateur → Notification` | ~ 50 par agriculteur, ~ 4 500 par resp. collecte et par saison | **non** | collection séparée + TTL |
| `Verger → DonneeMeteo` | **8 760 par an et par verger** | **non**, et très vite | collection time series |

**Calcul pour la météo** (c'est l'évaluation de la diapo 28 : *« un capteur
envoie une mesure par seconde, comment stocker les mesures ? »* — réponse B,
une collection à part) : un relevé pèse environ 110 octets en BSON
(`vergerId`, `date`, trois mesures). Imbriqué dans le verger, il ajouterait
8 760 × 110 o ≈ **0,96 Mo par an** au document. La limite de 16 Mo ne serait
atteinte qu'après 16 ans, mais le problème arrive bien avant : la carte lit
les 1 600 vergers, elle transporterait alors 1 600 × 0,96 Mo ≈ **1,5 Go**
d'historique météo qu'elle n'affiche pas, et chaque relevé horaire réécrirait
un document qui grossit.

---

## 5. Étape 3 — Imbriquer ou référencer : les règles de transformation

### 5.1 Relation par relation

Le cours (diapo 18) donne la traduction par défaut de chaque élément UML et la
vérification à faire avant de la valider. Décision prise pour chaque relation :

| Relation UML | Par défaut (cours) | Vérification | Décision | Justification |
|---|---|---|---|---|
| Héritage `Utilisateur` | une collection + champ type | champs propres à chaque sous-classe ? | **1 collection** `utilisateurs`, `role` + sous-document `profil` | la connexion cherche « un compte par email » quel que soit le rôle : une seule collection = une seule requête |
| Héritage `Ressource` | une collection + champ type | idem | **1 collection** `ressources`, `type` + `attributsSpecifiques` | le calendrier logistique liste toutes les ressources, tous types confondus |
| Composition `Verger *-- Parcelle` | imbriquer | nombre de parties borné ? **non** (centaines) | **référencer** : `parcelles.vergerId` | tableau non borné ; la liste et la carte relisent le verger entier à chaque affichage |
| Composition `Tournee *-- AffectationRessource` | imbriquer | borné ? **oui** (5 à 8) | **imbriquer** `ressourcesAffectees` | toujours lue avec la tournée, modifiée en un seul `updateOne` atomique |
| Association `Tournee → Recolte` | id du parent dans l'enfant | lue seule ? **oui** | **tableau d'ids** `recolteIds` + référence inverse `recoltes.tourneeId` | la récolte vit avant et après sa tournée (déclarée, annulée, replanifiée) : cycle de vie propre |
| Association `Parcelle → VarieteOlive` (N–1) | référence | partagée, change rarement ? **oui** | **référence étendue** `variete: {varieteId, nom}` | le nom s'affiche sans jointure ; une variété ne change pas de nom (diapo 17 : copier ce qui change rarement) |
| Association `Verger → AlerteVerger` | id du parent dans l'enfant | non borné, écrit en pic | **référencer** + copie `vergerSnapshot {nom, localisation}` | la carte des alertes s'affiche sans lire `vergers` |
| Association `ResponsablePressoir → Pressoir` (1–1) | imbriquer | même cycle de vie ? **non** | **référence dans les deux sens** + index unique partiel | un pressoir existe sans compte, un compte contient un mot de passe : deux entités indépendantes |
| Association `Pressoir → ReceptionPressoir` | id du parent dans l'enfant | non borné | **référencer** `pressoirId` | volume cumulé |
| Association `Utilisateur → Notification` | id du parent dans l'enfant | non borné, volatile | **référencer** + TTL 90 j | la purge automatique remplace un tableau qu'il faudrait nettoyer |
| Association `Verger → DonneeMeteo` | id du parent dans l'enfant | 8 760/an | **time series** (`metaField: vergerId`) | regroupement et compression automatiques (§6.4) |
| Classe calculée `StatistiqueAgregee` | — | coût du calcul à chaque lecture ? | **vue matérialisée** recalculée toutes les 30 min | §8.1 : 15 fois plus rapide mesuré |

### 5.2 Les règles de transformation appliquées (R1 à R11)

Chaque règle est décrite en détail dans
[03-regles-transformation.md](03-regles-transformation.md). Ici, une règle =
un exemple concret, du diagramme au document.

| Règle | Énoncé | Exemple dans OliveConnect |
|---|---|---|
| **R1** | Une classe racine (agrégat) → une collection | `Recolte` → collection `recoltes` |
| **R2** | Composition bornée, cycle de vie partagé → embarquement | `AffectationRessource` → tableau `tournees.ressourcesAffectees` |
| **R3** | Cycle de vie indépendant ou forte volumétrie → référence | `Parcelle` → `parcelles.vergerId` |
| **R4** | Référence lue avec son origine → dénormalisation partielle | `parcelles.variete: {varieteId, nom}`, `alertes.vergerSnapshot` |
| **R5** | Hiérarchie d'héritage → collection unique avec discriminant | `utilisateurs.role`, `ressources.type` |
| **R6** | Association *-* → tableau de références côté point d'entrée | `tournees.recolteIds` (la tournée est le point d'entrée du planning) |
| **R7** | Agrégation coûteuse → vue matérialisée | `statistiquesAgregees` |
| **R8** | Flux externe à très forte fréquence → time series | `donneesMeteo`, `donneesCapteurMaturite` |
| **R9** | Donnée volatile → TTL | `notifications` (90 jours) |
| **R10** | Énumération UML → chaîne validée, pas de collection | `statut: "VALIDEE"`, contrôlé par `$jsonSchema` (`enum`) |
| **R11** | Un index se justifie par une requête réelle, sinon il se supprime | `{vergerId: 1}` supprimé de `alertes`, `{destinataireId: 1}` supprimé de `notifications` |

**Exemple complet, de la classe au document (R3 + R4)** :

```text
UML :  Verger "1" *-- "1..*" Parcelle    Parcelle "0..*" --> "1" VarieteOlive
```
```js
// vergers : le verger ne contient PAS ses parcelles (R3 : non borné)
{ _id: ObjectId("…a1"), nom: "alibey", agriculteurId: "…", superficie: 3.5,
  localisation: { type: "Point", coordinates: [10.71, 34.74] }, statut: "MATURITE_OPTIMALE" }

// parcelles : la parcelle porte la référence vers son verger (R3)
// et une copie du nom de sa variété (R4 : référence étendue)
{ _id: ObjectId("…p1"), vergerId: "…a1", nom: "P1", superficie: 1.2, nombreArbres: 140,
  variete: { varieteId: "…v1", nom: "Chemlali" } }
```

---

## 6. Structure des collections et motifs de conception

### 6.1 Les 14 collections

| Collection | Nature | Documents (5 saisons, estimé) | Pourquoi une collection à part |
|---|---|---|---|
| `utilisateurs` | référentiel polymorphe | 840 | héritage → une collection (R5) |
| `varietesOlive` | référentiel | 3 | chargé par le flux externe, copié dans les parcelles |
| `vergers` | métier, géolocalisé | 1 600 | racine de l'agrégat, lue par la carte |
| `parcelles` | métier | 6 684 | composition non bornée (R3) |
| `alertes` | métier, écriture en pic | 24 000 | non borné, cycle de vie propre |
| `recoltes` | métier | 16 000 | existe avant et après sa tournée |
| `tournees` | métier | 3 463 | point d'entrée du planning |
| `ressources` | référentiel polymorphe | 310 | héritage → une collection (R5) |
| `pressoirs` | référentiel | 5 | quelques unités |
| `chargesPressoir` | compteur précalculé | 3 000 | motif calculé, contrôle atomique (§8.2) |
| `receptionsPressoir` | métier, écriture en saison | 6 596 | non borné |
| `notifications` | volatile | 11 000 à 35 000 (TTL) | non borné, purgé automatiquement |
| `donneesMeteo`, `donneesCapteurMaturite` | time series | 4,6 M / saison | flux à très forte fréquence (R8) |
| `statistiquesAgregees` | vue matérialisée polymorphe | 29 016 | calcul coûteux fait à l'avance (R7) |

Exemple de document pour chacune : [02-schema-nosql.md](02-schema-nosql.md) §2.

### 6.2 Motif polymorphe (diapo 19)

*Problème du cours : entités proches, champs différents.* Trois collections
l'appliquent :

```js
// utilisateurs : discriminant "role", champs propres dans "profil"
{ email: "agri1@…", role: "AGRICULTEUR",          profil: { cin: "…", adresse: "…" } }
{ email: "pr1@…",   role: "RESPONSABLE_PRESSOIR", profil: { pressoirId: "…" } }

// ressources : discriminant "type", champs propres dans "attributsSpecifiques"
{ type: "BENNE",    libelle: "Benne 3",  attributsSpecifiques: { capaciteKg: 1000 } }
{ type: "MATERIEL", libelle: "Filets",   attributsSpecifiques: { nature: "filet", quantiteDisponible: 40 } }

// statistiquesAgregees : discriminant "type", cibleId = verger, pressoir ou "GLOBAL"
{ type: "VERGER",   cibleId: "…", periode: "2026-12", quantiteRecoltee: 780 }
{ type: "PRESSOIR", cibleId: "…", periode: "2026-12", poidsRecu: 1809, tauxUtilisationCapacite: 0.07 }
```

**Pourquoi une collection et pas une par sous-classe** : le cours compare les
deux options (diapo 19). Avec une collection par rôle, la connexion devrait
interroger six collections pour trouver un email. Ici : une requête, servie
par l'index unique `{email: 1}`. Le prix : MongoDB ne contrôle pas le contenu
de `profil` ou `attributsSpecifiques` ; c'est le service qui le valide
(`AttributsRessource` refuse une `capaciteKg` sur un ouvrier).

### 6.3 Motif calculé (diapo 21)

*Problème : même calcul à chaque lecture ; idée : stocker le résultat, le
mettre à jour à l'écriture.*

| Valeur stockée | Au lieu de | Mise à jour |
|---|---|---|
| `chargesPressoir.poidsRecu` | `$sum` des réceptions du jour à chaque pesée | `$inc` atomique à chaque réception |
| `vergers.niveauMaturite`, `dateDerniereMesureMaturite` | lire `donneesCapteurMaturite` pour chaque verger de la carte | à l'import d'un relevé |
| `statistiquesAgregees` (tous les indicateurs) | agrégation à chaque ouverture du tableau de bord | toutes les 30 min (`STATS_CRON`) |

Le coût annoncé par le cours (*« une écriture de plus »*) est accepté parce
que la lecture est bien plus fréquente que l'écriture : la carte lit 1 600
niveaux de maturité à chaque affichage, alors qu'un niveau change 4 fois par
jour.

### 6.4 Motif bucket, appliqué par MongoDB lui-même (diapo 21)

*Problème du cours : millions de petits documents ; idée : regrouper les
éléments par période.* Le cours montre un bucket écrit à la main (`capteur_id`,
`debut`, tableau `mesures` borné à 3 600). Une collection **time series** fait
exactement cela automatiquement :

```js
db.createCollection("donneesMeteo", {
  timeseries: { timeField: "date", metaField: "vergerId", granularity: "hours" } })
```

**Mesuré** : 1 152 000 relevés insérés sont stockés dans **3 200 buckets**
internes (`system.buckets.donneesMeteo`), soit **360 relevés par bucket** (un
bucket par verger et par période de 15 jours environ). Conséquences mesurées :

- **stockage** : 13,5 Mo de données occupent **3,7 Mo** sur disque (÷ 3,7) ;
- **lecture** : la dernière mesure d'un verger ouvre **2 buckets** avec l'index
  automatique `{vergerId, date}`, contre **3 200** sans (× 1 600).

L'application insère et lit des relevés simples (`DonneeMeteo`) : le
regroupement est invisible pour le code.

### 6.5 Référence étendue et subset (diapo 20)

*Problème : `$lookup` trop fréquent ; idée : copier quelques champs stables de
l'entité liée.* `alertes.vergerSnapshot {nom, localisation}` affiche la carte
des alertes sans lire `vergers` ; `parcelles.variete {varieteId, nom}` affiche
la variété sans lire `varietesOlive`. Règle du cours respectée (diapo 17) : on
copie le **nom** et la **position** (qui ne changent pas), jamais un niveau de
maturité ou un statut (qui changent souvent).

### 6.6 Motifs non retenus, et pourquoi

| Motif | Problème qu'il résout | Pourquoi pas ici |
|---|---|---|
| Outlier (diapo 22) | quelques documents hors norme (best-seller à 100 000 avis) | aucune relation imbriquée n'a de cas extrême : les seules susceptibles d'en avoir (parcelles) sont déjà référencées |
| Versionnement du schéma (`schema_version`) | lire v1 et v2 pendant une migration progressive | les changements de forme sont migrés **en une fois au démarrage** par `DatabaseBootstrap` (parcelles sorties des vergers, statistiques reconstruites) ; le volume le permet |
| Arbres (diapo 23) | hiérarchies (catégories) | aucune hiérarchie dans les données |

---

## 7. Étape 4 — Contrôle : les index, mesurés avec et sans

### 7.1 Protocole de mesure

- **Base** : MongoDB 8.3.11 **jetable** (port 27019, hors de la base de
  l'application), remplie par [mesures/generer.js](mesures/generer.js) aux
  volumes du §4.1, avec **exactement les index du code** (annotations des
  entités et `DatabaseBootstrap`). Données pseudo-aléatoires à graine fixe :
  un nouveau lancement redonne les mêmes données.
- **Avec index** : la requête telle que le code l'envoie ; MongoDB choisit
  son plan.
- **Sans index** : la même requête avec `hint({$natural: 1})`, qui force le
  parcours complet (COLLSCAN) sans supprimer l'index.
- **Mesures** : `explain("executionStats")` donne le plan, les clés et les
  documents examinés ; le temps est la moyenne de 30 exécutions après une
  exécution de préchauffage ([mesures/mesurer.js](mesures/mesurer.js)).
- **Machine** : Intel Core i7-14650HX, 16 Go de RAM, client et serveur sur la
  même machine. Les temps incluent un aller-retour client d'environ 1,5 à
  2 ms : c'est pourquoi aucune requête ne descend sous ~1,8 ms. **Le nombre de
  documents examinés est la mesure fiable** ; le temps donne l'ordre de
  grandeur.

Rappel du cours (diapo 49) : `COLLSCAN` = parcours complet, `IXSCAN` = index
utilisé ; *« totalDocsExamined doit rester proche de nReturned »*.

### 7.2 Résultats : les 20 requêtes fréquentes (mesuré)

Sélectivité = documents renvoyés ÷ documents de la collection (§7.4).

| # | Cas d'utilisation | Collection (docs) | Index utilisé | Sélectivité | Avec index : plan · docs lus · ms | Sans index : plan · docs lus · ms | Gain (docs lus) |
|---|---|---|---|---|---|---|---|
| 1 | Connexion | `utilisateurs` (840) | `{email: 1}` unique | 0,12 % | EXPRESS_IXSCAN · 1 · 2,4 | COLLSCAN · 840 · 3,1 | × 840 |
| 2 | Demandes de compte en attente | `utilisateurs` (840) | `{role: 1}` | 3,81 % | FETCH > IXSCAN · **800** · 4,8 | COLLSCAN · 840 · **3,4** | × 1 (voir §7.4) |
| 3 | Comptes d'un rôle rare | `utilisateurs` (840) | `{role: 1}` | 0,60 % | FETCH > IXSCAN · 5 · 2,1 | COLLSCAN · 840 · 2,7 | × 168 |
| 4 | Mes vergers | `vergers` (1 600) | `{agriculteurId: 1, statut: 1}` (préfixe) | 0,13 % | FETCH > IXSCAN · 2 · 2,0 | COLLSCAN · 1 600 · 3,5 | × 800 |
| 5 | Carte : vergers à moins de 5 km | `vergers` (1 600) | `{localisation: "2dsphere"}` | 1,50 % | GEO_NEAR_2DSPHERE > FETCH > IXSCAN · 40 · 6,8 | **impossible** : `$nearSphere` exige l'index | — |
| 6 | Carte : vergers dans un rayon (sans tri) | `vergers` (1 600) | `{localisation: "2dsphere"}` | 1,50 % | FETCH > IXSCAN · 43 · 2,7 | COLLSCAN · 1 600 · 6,2 | × 37 |
| 7 | Parcelles d'un verger | `parcelles` (6 684) | `{vergerId: 1}` | 0,06 % | SORT > FETCH > IXSCAN · 4 · 2,5 | SORT > COLLSCAN · 6 684 · 8,4 | × 1 671 |
| 8 | File de planification | `recoltes` (16 000) | `{statut: 1, dateSouhaitee: 1}` (ESR) | 1,89 % | FETCH > IXSCAN · 302 · 7,2 | **SORT** > COLLSCAN · 16 000 · 21,8 | × 53 |
| 9 | Mes récoltes | `recoltes` (16 000) | `{agriculteurId: 1}` | 0,09 % | FETCH > IXSCAN · 15 · 2,3 | COLLSCAN · 16 000 · 15,7 | × 1 067 |
| 10 | File des alertes ouvertes | `alertes` (24 000) | `{statut: 1, dateSignalement: -1}` (ESR) | 2,96 % | FETCH > SORT_MERGE > IXSCAN · 711 · 15,9 | **SORT** > COLLSCAN · 24 000 · 38,2 | × 34 |
| 11 | Mes signalements | `alertes` (24 000) | `{agriculteurId: 1}` | 0,18 % | FETCH > IXSCAN · 42 · 2,3 | COLLSCAN · 24 000 · 24,3 | × 571 |
| 12 | Tournées d'une semaine | `tournees` (3 463) | `{dateTournee: 1}` | 0,84 % | FETCH > IXSCAN · 29 · 3,1 | COLLSCAN · 3 463 · 6,6 | × 119 |
| 13 | Tournées occupantes du jour | `tournees` (3 463) | `{statut: 1, dateTournee: 1}` (ESR) | 0,06 % | FETCH > IXSCAN · 2 · 2,2 | COLLSCAN · 3 463 · 6,0 | × 1 732 |
| 14 | Calendrier d'une ressource | `tournees` (3 463) | `{"ressourcesAffectees.ressourceId": 1, dateTournee: 1}` (multikey) | 2,92 % | FETCH > IXSCAN · 101 · 6,3 | **SORT** > COLLSCAN · 3 463 · 19,0 | × 34 |
| 15 | Réceptions d'un pressoir | `receptionsPressoir` (6 596) | `{pressoirId: 1, dateReception: -1}` | **19,36 %** | FETCH > IXSCAN · 1 277 · 18,0 | **SORT** > COLLSCAN · 6 596 · 22,7 | × 5 |
| 16 | Une pesée par benne et par tournée | `receptionsPressoir` (6 596) | `{tourneeId: 1}` | 0,02 % | LIMIT > FETCH > IXSCAN · 1 · 1,8 | LIMIT > COLLSCAN · 1 057 · 2,7 | × 1 057 |
| 17 | Compteur de charge du jour | `chargesPressoir` (3 000) | `{pressoirId: 1, jour: 1}` unique | 0,03 % | FETCH > IXSCAN · 1 · 1,8 | COLLSCAN · 3 000 · 4,1 | × 3 000 |
| 18 | Tableau de bord d'un mois | `statistiquesAgregees` (29 016) | `{periode: 1}` | 2,78 % | FETCH > IXSCAN · 806 · 9,2 | COLLSCAN · 29 016 · 32,6 | × 36 |
| 19 | Tendance sur 6 mois | `statistiquesAgregees` (29 016) | `{type: 1, cibleId: 1, periode: 1}` unique (ESR) | 0,02 % | FETCH > IXSCAN · 6 · 2,1 | **SORT** > COLLSCAN · 29 016 · 27,3 | × 4 836 |
| 20 | Dernière mesure météo d'un verger | `donneesMeteo` (1 152 000 relevés, 3 200 buckets) | `{vergerId: 1, date: 1}` (automatique) | 0,0001 % | FETCH > IXSCAN · 2 buckets · 1,2 | COLLSCAN · 3 200 buckets · 2,3 | × 1 600 |

**Ce qu'il faut retenir :**

- Avec index, **`totalDocsExamined` = `nReturned`** pour presque toutes les
  requêtes : c'est le critère du cours, l'index trouve directement les bons
  documents.
- Sans index, MongoDB lit **toute** la collection, quel que soit le nombre de
  résultats : 16 000 récoltes lues pour en montrer 15 à un agriculteur (n° 9).
- À ces volumes, tout reste rapide (< 40 ms) : une collection de quelques
  dizaines de milliers de documents tient en mémoire. **L'index ne sert pas à
  passer sous les 10 s aujourd'hui ; il sert à ce que le temps ne dépende plus
  de la taille de la collection.** C'est ce que montre la mesure suivante.

### 7.3 Ce que l'index fait gagner quand les données grossissent (mesuré)

Requête la plus fréquente de l'application (A, ~ 96 000 par jour) : le nombre
de notifications non lues d'un utilisateur, mesuré sur trois tailles de
collection (`count` avec et sans `{destinataireId: 1, lue: 1}`) :

| Notifications dans la collection | Avec index : plan · docs lus · clés · ms | Sans index : plan · docs lus · ms | Accélération |
|---|---|---|---|
| 35 000 (saison, avec TTL) | COUNT_SCAN · **0** · 45 · 2,7 | COLLSCAN · 35 000 · 28,4 | × 11 |
| 225 000 (5 ans **sans** TTL) | COUNT_SCAN · **0** · 283 · 3,0 | COLLSCAN · 225 000 · 163,1 | × 55 |
| 1 000 000 | COUNT_SCAN · **0** · 1 251 · 3,9 | COLLSCAN · 1 000 000 · 784,2 | × 201 |

- **Sans index, le temps est proportionnel à la taille** (28 → 163 → 784 ms) ;
  **avec index, il reste quasi constant** (2,7 → 3,0 → 3,9 ms). C'est la
  phrase du cours (diapo 38) : *« coût proportionnel à sa taille »* contre
  *« coût qui croît très lentement »*.
- **Zéro document lu** : `COUNT_SCAN` compte directement les entrées de
  l'index, sans ouvrir un seul document. C'est l'équivalent pour un comptage
  de la **requête couverte** du cours (diapo 53 : *« totalDocsExamined vaut
  0 »*).

**Le gain en coût (calculé à partir des mesures)**, pour 96 000 comptages par
jour :

| Taille de la collection | Temps serveur économisé par jour | Documents lus évités par jour |
|---|---|---|
| 35 000 | 96 000 × (28,4 − 2,7) ms ≈ **41 minutes** | 96 000 × 35 000 ≈ **3,4 milliards** |
| 225 000 | 96 000 × (163,1 − 3,0) ms ≈ **4 h 16** | ≈ 21,6 milliards |
| 1 000 000 | 96 000 × (784,2 − 3,9) ms ≈ **20 h 48** | ≈ 96 milliards |

À un million de notifications sans index, ce seul compteur occuperait un cœur
de processeur près de 21 heures par jour : le serveur ne suivrait plus. Avec
l'index, le même travail coûte 96 000 × 3,9 ms ≈ 6 minutes. Sur un hébergement
facturé à la ressource (Atlas, Render), c'est la différence entre une petite
instance et une grosse.

### 7.4 Sélectivité : quand un index sert, et quand il ne sert pas

**Définition** : la sélectivité d'une requête est la part de la collection
qu'elle renvoie.

- **Sélectivité forte** (petite part, ex. 0,12 % pour un email) : l'index va
  droit aux quelques documents utiles → **l'index est utile**.
- **Sélectivité faible** (grande part, ex. « tous les agriculteurs » = 95 %
  des comptes) : la requête renvoie de toute façon presque tout → lire l'index
  **puis** chaque document coûte plus cher que lire la collection d'un trait →
  **pas besoin d'index**, il peut même ralentir.

**Le cas mesuré de la file des demandes de compte (n° 2)** : la requête
`{role: "AGRICULTEUR", statutCompte: "EN_ATTENTE"}` renvoie 32 comptes. Mais
l'index `{role: 1}` ne connaît que le rôle, et `AGRICULTEUR` est un champ de
**sélectivité faible** (800 comptes sur 840). Mesure ([mesures/complement.js](mesures/complement.js)) :

| Index utilisé | Clés lues | Documents lus | Renvoyés | Temps moyen |
|---|---|---|---|---|
| `{role: 1}` (actuel) | 800 | 800 | 32 | 1,48 ms |
| aucun (COLLSCAN) | 0 | 840 | 32 | **1,09 ms** |
| `{role: 1, statutCompte: 1}` (composé) | 32 | 32 | 32 | **0,77 ms** |

L'index actuel est **plus lent que pas d'index du tout** : il lit 800 entrées,
puis 800 documents, pour en garder 32. Le composé `{role: 1, statutCompte: 1}`
rend la requête sélective (32 lus = 32 renvoyés). Il garde l'intérêt de
l'ancien, puisque `role` seul en est le **préfixe** (diapo 51) et qu'il sert
donc toujours `findByRole` (n° 3, rôle rare, sélectivité forte : × 168). Voir
§11.

**Sélectivité intermédiaire (n° 15)** : les réceptions d'un pressoir
représentent 19 % de la collection (5 pressoirs). L'index ne divise les
lectures que par 5 (18,0 ms contre 22,7 ms). Il reste utile pour deux raisons :
il livre les réceptions **déjà triées** par date (pas d'étape `SORT`), et
l'historique grandit à chaque saison alors que le nombre de pressoirs non.

**Repère pratique** : au-delà de 20 à 30 % de la collection, un index sur ce
seul champ ne fait plus gagner grand-chose. On combine alors le champ peu
sélectif avec un autre (composé), ou on n'indexe pas. C'est pourquoi
`recoltes` n'a **pas** d'index `{statut: 1}` seul : dans nos hypothèses, 55 %
des récoltes de la saison sont `TERMINEE`. Le statut n'est indexé qu'en tête d'un composé avec
la date, pour les statuts rares (`DEMANDEE`, 1,9 %).

### 7.5 Ordre des champs : la règle ESR

Règle du cours (diapo 52) : *« Égalité, puis Sort (tri), puis Range
(intervalle) »*. L'égalité isole un bloc contigu de l'index, déjà trié sur le
champ suivant.

| Requête | Égalité | Sort | Range | Index |
|---|---|---|---|---|
| File de planification | `statut = DEMANDEE` | `dateSouhaitee` ↑ | — | `{statut: 1, dateSouhaitee: 1}` |
| File des alertes | `statut ∈ {NOUVELLE, EN_COURS}` | `dateSignalement` ↓ | — | `{statut: 1, dateSignalement: -1}` |
| Tournées occupantes du jour | `statut ∈ {PLANIFIEE, EN_COURS}` | — | `dateTournee ∈ [J, J+1[` | `{statut: 1, dateTournee: 1}` |
| Tendance sur 6 mois | `type`, `cibleId` | `periode` ↑ | `periode ∈ [M−5, M]` | `{type: 1, cibleId: 1, periode: 1}` |
| Calendrier d'une ressource | `ressourceId` | `dateTournee` ↑ | `dateTournee ≥ aujourd'hui` | `{"ressourcesAffectees.ressourceId": 1, dateTournee: 1}` |

**Preuve mesurée** : dans le tableau §7.2, les requêtes 8, 10, 14 et 19 ont une
étape **`SORT`** sans index (tri en mémoire de toute la collection filtrée) et
**aucune** avec index : l'index les livre déjà dans l'ordre. La file des
alertes montre `SORT_MERGE` : avec `$in` sur deux statuts, MongoDB fusionne
deux blocs déjà triés, sans retrier.

**Le mauvais ordre, corrigé dans le projet** : `tournees` avait d'abord un
index `{dateTournee: 1, statut: 1}`. Une requête par statut seul ne pouvait
pas l'utiliser : *« score seul : non, ce n'est pas un préfixe »* (diapo 51).
Il a été réordonné en `{statut: 1, dateTournee: 1}`.

### 7.6 Les index spéciaux

| Type (cours diapo 55-56) | Index | Requête servie | Ce qu'on mesure ou garantit |
|---|---|---|---|
| **Unique** | `{email: 1}` | connexion | deux comptes ne peuvent pas avoir le même email ; 1 document lu (n° 1) |
| **Unique composé** | `{pressoirId: 1, jour: 1}` | compteur de charge | un seul compteur par pressoir et par jour, même si deux pesées le créent en même temps |
| **Unique partiel** | `{"profil.pressoirId": 1}`, filtre `{role: "RESPONSABLE_PRESSOIR", "profil.pressoirId": {$type: "string"}}` | association 1–1 | chaque pressoir a **un seul** compte. *Partiel*, sinon les 835 comptes sans pressoir seraient tous en doublon sur la valeur absente |
| **Géospatial `2dsphere`** | `{localisation: "2dsphere"}` | carte, proximité | sans lui, `$nearSphere` est **refusé** par MongoDB (mesure n° 5 : erreur) ; avec lui, 40 vergers examinés sur 1 600 |
| **Multikey** | `{"ressourcesAffectees.ressourceId": 1, dateTournee: 1}` | calendrier d'une ressource | une entrée d'index par élément du tableau (diapo 54) : une tournée de 7 ressources apparaît 7 fois dans l'index. D'où sa taille : 376 Ko, environ 7 fois `{statut, dateTournee}` (56 Ko) |
| **TTL** | `{dateEnvoi: 1}, expireAfterSeconds: 7776000` | — (purge) | voir ci-dessous |
| **Automatique (time series)** | `{vergerId: 1, date: 1}` | dernière mesure | 2 buckets lus au lieu de 3 200 (n° 20) |

**L'index TTL, mesuré** : 225 000 notifications réparties sur 5 ans ont été
insérées, puis l'index TTL de 90 jours créé. Le processus de purge de MongoDB
(qui passe toutes les 60 secondes) a supprimé tout ce qui dépassait 90 jours :
**225 000 → 11 160 notifications en 46 secondes**, sans une ligne de code dans
l'application. C'est la différence entre les lignes « 225 000 » et « 35 000 »
du §7.3 : le TTL garde la collection petite, donc toutes ses requêtes rapides.

### 7.7 Le prix d'un index (mesuré)

*« Un index n'est jamais gratuit »* (diapo 58) : il se paie en écriture et en
espace.

**En écriture** : 20 000 notifications insérées par lots de 1 000 :

| Collection | Temps d'insertion | Par document |
|---|---|---|
| sans index (sauf `_id`) | 329 ms | 16 µs |
| avec les 3 index du code (2 composés + TTL) | 539 ms | 27 µs (**+ 64 %**) |

Le compromis est largement favorable : ~ 400 notifications écrites par jour
coûtent 400 × 11 µs ≈ **4 ms de plus par jour**, contre 41 minutes à 20 h
économisées à la lecture (§7.3).

**En espace** (mesuré, base de 5 saisons, après compression WiredTiger) :

| Collection | Documents | Données (Ko, non compressées) | Sur disque (Ko) | Index (Ko) | Détail des index (Ko) |
|---|---|---|---|---|---|
| `alertes` | 24 000 | 9 286 | 1 660 | 1 124 | `_id` 260, `statut_dateSignalement` 288, `geolocalisation_2dsphere` 328, `agriculteurId` 248 |
| `chargesPressoir` | 3 000 | 290 | 92 | 116 | `_id` 56, `pressoirId_jour` 60 |
| `donneesMeteo` | 1 152 000 relevés | 13 530 | 3 684 | 160 | `vergerId_date` 160 |
| `notifications` | 1 000 000 | 167 969 | 24 360 | 30 924 | `_id` 10 512, `destinataireId_lue` 8 836, `destinataireId_dateEnvoi` 11 576 |
| `parcelles` | 6 684 | 1 192 | 200 | 176 | `_id` 92, `vergerId` 84 |
| `receptionsPressoir` | 6 596 | 1 656 | 264 | 276 | `_id` 92, `pressoirId_dateReception` 96, `tourneeId` 88 |
| `recoltes` | 16 000 | 4 129 | 912 | 560 | `_id` 184, `agriculteurId` 172, `statut_dateSouhaitee` 204 |
| `ressources` | 310 | 52 | 24 | 40 | `_id` 20, `type_statut` 20 |
| `statistiquesAgregees` | 29 016 | 3 849 | 724 | 1 088 | `_id` 304, `type_cibleId_periode` 536, `periode` 248 |
| `tournees` | 3 463 | 3 571 | 532 | 596 | `_id` 60, `statut_dateTournee` 56, `chefEquipeId` 48, `ressourcesAffectees.ressourceId_dateTournee` 376, `dateTournee` 56 |
| `utilisateurs` | 840 | 171 | 60 | 96 | `_id` 24, `email` 32, `role` 20, `un_compte_par_pressoir` 20 |
| `vergers` | 1 600 | 392 | 124 | 144 | `_id` 32, `localisation_2dsphere` 40, `agriculteurId_statut` 48, `statut` 24 |

Observation : sur les petites collections, les index pèsent **autant que les
données compressées** (ex. `chargesPressoir` 116 Ko d'index pour 92 Ko de
données). C'est pour cela qu'on n'indexe que les champs des requêtes
fréquentes (R11). Les index **retirés** du projet pour cette raison :

| Index retiré | Raison |
|---|---|
| `alertes {vergerId: 1}` | aucune requête ne filtre sur `vergerId` (diapo 58 : n'indexer que les champs utilisés) |
| `notifications {destinataireId: 1}` | redondant : préfixe strict de `{destinataireId: 1, lue: 1}` (diapo 51) |
| `recoltes {vergerId: 1}`, `{tourneeId: 1}` | jamais utilisés comme filtre ; `recoltes` est une collection très écrite |
| `tournees {dateTournee: 1, statut: 1}` | mauvais ordre, remplacé par `{statut: 1, dateTournee: 1}` (§7.5) |

**Vérification automatique** : `ConceptionCoherenceTest.index_duCode_documentesDansLeSchema`
fait échouer `mvn test` si un index du code n'est pas documenté dans
[02-schema-nosql.md](02-schema-nosql.md).

---

## 8. Requêtes précalculées et optimisation du stockage

### 8.1 Précalculer plutôt que recalculer : le tableau de bord (mesuré)

Le sujet demande un tableau de bord *« calculé par agrégation sur les données
massives »*. Deux façons de l'obtenir :

| Méthode | Ce qui s'exécute à l'ouverture de l'écran | Temps mesuré (novembre 2026) |
|---|---|---|
| **À la volée** | 2 agrégations : `recoltes` (`$match` → `$lookup` vergers → `$facet`/`$group`) et `receptionsPressoir` (`$match` → `$facet`/`$group`) | **140 ms** |
| **Précalculé** (retenu, R7) | `find({periode: "2026-11"})` sur `statistiquesAgregees`, servi par `{periode: 1}` | **9,3 ms** (× 15) |

Le calcul à la volée lit ici 680 documents sources ; son temps grandit avec les
données du mois (plus de récoltes en pleine saison), alors que la lecture
précalculée ne dépend que du nombre de vergers. Le calcul a lieu toutes les
30 minutes (`STATS_CRON`), en arrière-plan, au lieu d'avoir lieu à chaque
ouverture d'écran (~ 200 par jour). Prix accepté : les chiffres ont jusqu'à
30 minutes de retard, ce qu'affiche l'écran (« Calculé le … à … »).

**Optimisations dans les pipelines eux-mêmes** :

- `$match` **en premier** : il utilise l'index et réduit le volume avant les
  `$lookup`, qui sont coûteux.
- **`$facet`** : la collection source n'est parcourue **qu'une fois**, et
  plusieurs regroupements en sortent (par verger, global, par qualité, par
  pressoir) au lieu d'autant d'agrégations.
- Écriture par **upsert** sur la clé unique `{type, cibleId, periode}`, puis
  suppression des documents périmés : l'écran ne voit jamais un mois vide
  pendant le recalcul.

### 8.2 Atomicité au lieu de transaction : la capacité des pressoirs

Le cours (diapo 24) : *« si une opération fréquente exige une transaction,
revoir le schéma : ce qui doit changer ensemble gagne à être imbriqué »*.
Chaque pesée doit vérifier la capacité **et** l'incrémenter. Avec une somme
sur `receptionsPressoir`, deux pesées simultanées passeraient toutes les deux
le contrôle. La solution est de mettre la capacité du jour et le compteur
**dans le même document** (`chargesPressoir`), puis de faire condition et
incrément en une seule opération atomique :

```js
db.chargesPressoir.findOneAndUpdate(
  { pressoirId: "…", jour: "2026-12-06",
    $expr: { $lte: [ { $add: ["$poidsRecu", 850] },
                     { $ifNull: ["$capaciteAnnoncee", 5000] } ] } },
  { $inc: { poidsRecu: 850 } },
  { returnDocument: "after" })      // null si la capacité serait dépassée → 409
```

Testé : 20 réservations de 100 kg lancées en parallèle sur 1 000 kg par jour →
**exactement 10** acceptées
(`ReceptionPressoirAmeliorationsTest.reservationsSimultanees_neDepassentJamaisLaCapaciteDuJour`).

### 8.3 Optimisation de la structure de stockage

| Technique | Effet (mesuré quand indiqué) |
|---|---|
| Time series pour la météo | 1 152 000 relevés → 3 200 buckets ; 13,5 Mo → **3,7 Mo** sur disque |
| Compression WiredTiger (par défaut) | données divisées par 4 à 7 sur disque (ex. `alertes` 9,3 Mo → 1,7 Mo) |
| TTL sur `notifications` | 225 000 → 11 160 documents en 46 s |
| Pas de tableau non borné dans un document | aucun document ne grossit sans fin, aucune réécriture de gros document |
| Références étendues (`vergerSnapshot`, `variete`) | carte des alertes et parcelles affichées sans jointure |
| Lectures groupées `$in` au lieu de N+1 | l'écran Tournées : un aller-retour par collection annexe au lieu d'un par tournée |
| Résumé des parcelles en **une** agrégation | `$match {vergerId: {$in: […]}}` + `$group` pour toute la liste des vergers |
| Validateurs `$jsonSchema` | refus en base d'un document invalide (statut hors énumération, poids ≤ 0), même hors API |

---

## 9. Réplication et sharding

> Ces notions sont l'objet du chapitre suivant du cours (*« Prochain chapitre :
> réplication et sharding »*, diapo 73). Cette section explique les choix du
> projet avec le vocabulaire standard de MongoDB.

### 9.1 Réplication : un *replica set*, même en développement

**Principe** : un *replica set* est un groupe de serveurs qui gardent la même
copie des données. Un **primaire** reçoit toutes les écritures et les
transmet aux **secondaires**. Si le primaire tombe, les secondaires élisent un
nouveau primaire en quelques secondes : l'application continue.

| Où | Configuration | Pourquoi |
|---|---|---|
| Développement (`docker compose`, poste local) | replica set **à un seul membre** `rs0` (`?replicaSet=rs0` dans `MONGODB_URI`) | MongoDB n'autorise les **transactions multi-documents** que sur un replica set. `TourneeService.planifier` en utilise une (`@Transactional`, `MongoTransactionManager`) : la tournée et ses récoltes doivent être écrites ensemble |
| Production (MongoDB Atlas, `docs/deployment/render.md`) | replica set de **3 membres** géré par Atlas | **haute disponibilité** : un membre peut tomber sans interruption ; écritures confirmées par la majorité (`w: "majority"`) donc non perdues en cas de bascule |
| Sauvegarde (`docs/deployment/sauvegarde-restauration.md`) | `mongodump` quotidien | la réplication protège contre une **panne**, pas contre une **erreur** (une suppression est répliquée aussi) : la sauvegarde reste nécessaire |

### 9.2 Sharding : pas nécessaire, et pourquoi

**Principe** : le *sharding* répartit **une** collection entre plusieurs
serveurs (*shards*), selon une **clé de partitionnement** (*shard key*). On
l'utilise quand une seule machine ne suffit plus : données plus grosses que
son disque ou sa RAM, ou écritures plus nombreuses qu'un seul primaire ne
peut en absorber.

**Calcul pour OliveConnect** (mesures du §7.7) :

| Grandeur | Valeur | Ordre de grandeur d'un seul serveur |
|---|---|---|
| Toutes les collections métier (hors météo et notifications), 5 saisons, sur disque | ~ 4,6 Mo de données + ~ 4,2 Mo d'index | dizaines à centaines de Go |
| Météo, une année complète (1 relevé / h / verger) | 3,7 Mo / mois × 12 ≈ **45 Mo** | idem |
| Pic d'écriture (import météo) | 38 400 / jour ≈ **0,4 écriture / s** | milliers d'écritures / s |

Les données tiennent plusieurs centaines de fois dans la RAM d'une seule
machine : le sharding n'apporterait que de la complexité (routeur `mongos`,
serveurs de configuration, transactions plus coûteuses entre shards).
**Décision : pas de sharding.**

**Si la coopérative grandissait** (le sujet demande de justifier les « clés de
partitionnement »), les candidates sont dans
[02-schema-nosql.md §3](02-schema-nosql.md#3-clés-de-partitionnement-perspective-sharding).
Une bonne clé de partitionnement doit avoir :

1. une **forte cardinalité** (beaucoup de valeurs différentes), sinon tout
   tombe sur quelques shards ;
2. une **répartition des écritures** : une clé qui ne fait que croître (une
   date seule) envoie toutes les insertions sur le dernier shard (point
   chaud) ;
3. l'**alignement sur les requêtes fréquentes**, pour qu'une requête n'aille
   que sur un shard au lieu de tous.

| Collection | Clé candidate | Critères |
|---|---|---|
| `donneesMeteo` / `donneesCapteurMaturite` | `{vergerId, date}` (méta + temps, imposée pour une time series) | 1 600 vergers = forte cardinalité ; la date seule ferait un point chaud, `vergerId` en tête répartit ; « mesures d'un verger » va sur un seul shard |
| `alertes` | `{vergerId: 1, dateSignalement: 1}` | regroupe les alertes d'un verger, étale les écritures de la saison |
| `receptionsPressoir` | `{pressoirId: "hashed"}` ou `{pressoirId: 1, dateReception: 1}` | seulement 5 pressoirs : `pressoirId` seul serait de cardinalité trop faible, il faut la date en second, ou un index haché (diapo 57 : *« usage principal : répartir les données entre machines »*) |

---

## 10. Exemples de requêtes : mongosh et Spring Data

Chaque exemple montre la requête MongoDB et la méthode Java qui l'envoie.

**1. Connexion — égalité sur un champ unique**
```js
db.utilisateurs.findOne({ email: "agri1@oliveconnect.tn" })          // IXSCAN {email: 1}, 1 document lu
```
```java
Optional<Utilisateur> findByEmail(String email);                        // UtilisateurRepository
```

**2. Mes vergers — préfixe d'un index composé**
```js
db.vergers.find({ agriculteurId: "…" })                               // IXSCAN {agriculteurId: 1, statut: 1}
db.vergers.find({ agriculteurId: "…", statut: "MATURITE_OPTIMALE" }) // même index, les deux champs
```
```java
List<Verger> findByAgriculteurId(String agriculteurId);
List<Verger> findByAgriculteurIdAndStatut(String agriculteurId, StatutVerger statut);
```

**3. Carte — proximité géographique**
```js
db.vergers.find({ localisation: { $nearSphere: {
  $geometry: { type: "Point", coordinates: [10.76, 34.74] }, $maxDistance: 5000 } } })
```
```java
List<Verger> findByLocalisationNear(Point point, Distance distance);   // Distance en km (Metrics.KILOMETERS)
```

**4. File de planification — règle ESR**
```js
db.recoltes.find({ statut: "DEMANDEE" }).sort({ dateSouhaitee: 1 })   // pas d'étape SORT
```
```java
List<Recolte> findByStatutOrderByDateSouhaiteeAsc(StatutRecolte statut);
```

**5. Calendrier d'une ressource — index multikey sur un tableau imbriqué**
```js
db.tournees.find({ "ressourcesAffectees.ressourceId": "…", dateTournee: { $gte: ISODate("2026-12-06") } })
           .sort({ dateTournee: 1 })
```
```java
List<Tournee> findByRessourcesAffecteesRessourceIdAndDateTourneeGreaterThanEqualOrderByDateTourneeAsc(
        String ressourceId, Instant depuis);
```

**6. Compteur de la cloche — comptage par l'index seul**
```js
db.notifications.countDocuments({ destinataireId: "…", lue: false })  // COUNT_SCAN, 0 document lu
```
```java
long countByDestinataireIdAndLueFalse(String destinataireId);
```

**7. Tout marquer comme lu — mise à jour multiple sans lecture préalable**
```js
db.notifications.updateMany({ destinataireId: "…", lue: false }, { $set: { lue: true } })
```
```java
@Query("{ 'destinataireId': ?0, 'lue': false }")
@Update("{ '$set': { 'lue': true } }")
long marquerToutesLues(String destinataireId);
```

**8. Tendance sur 6 mois — `@Query` avec intervalle et tri**
```js
db.statistiquesAgregees.find({ type: "GLOBAL", cibleId: "GLOBAL",
  periode: { $gte: "2026-07", $lte: "2026-12" } }).sort({ periode: 1 })
```
```java
@Query(value = "{ 'type': ?0, 'cibleId': ?1, 'periode': { $gte: ?2, $lte: ?3 } }", sort = "{ 'periode': 1 }")
List<StatistiqueAgregee> findTendance(TypeStatistique type, String cibleId, String du, String au);
```

**9. Tableau de bord — agrégation avec `$facet` (exécutée par le job, pas par l'écran)**
```js
db.receptionsPressoir.aggregate([
  { $match: { dateReception: { $gte: ISODate("2026-11-01"), $lt: ISODate("2026-12-01") } } },
  { $facet: {
      global:      [ { $group: { _id: null, poids: { $sum: "$poids" }, bennes: { $sum: 1 } } } ],
      parQualite:  [ { $group: { _id: "$qualite", poids: { $sum: "$poids" } } } ],
      parPressoir: [ { $group: { _id: "$pressoirId", poids: { $sum: "$poids" } } } ] } } ])
```
En Java : `MongoTemplate.aggregate(Aggregation.newAggregation(match(…), facet(…)), …)` dans
`StatistiqueAggregationService` (le cahier des charges réserve `MongoTemplate`
aux agrégations et aux mises à jour atomiques).

**10. Dernière mesure météo — time series**
```js
db.donneesMeteo.find({ vergerId: "…" }).sort({ date: -1 }).limit(1)   // 2 buckets lus
```
```java
Optional<DonneeMeteo> findTopByVergerIdOrderByDateDesc(String vergerId);
```

**Vérifier soi-même un index** (diapo 49) : ajouter `.explain("executionStats")`
à n'importe laquelle de ces requêtes, et comparer `totalDocsExamined` à
`nReturned`.

---

## 11. Limites et améliorations

| Constat (mesuré) | Amélioration proposée | Effet attendu |
|---|---|---|
| `utilisateurs {role: 1}` est de sélectivité faible pour `AGRICULTEUR` : la file des demandes lit 800 documents pour en renvoyer 32, plus lentement qu'un parcours complet (§7.4) | remplacer par `{role: 1, statutCompte: 1}` | 32 documents lus ; `findByRole` reste servi par le préfixe. **Non appliqué** : à 840 comptes le gain est de 0,7 ms ; à décider |
| `vergers {statut: 1}` : 5 valeurs possibles, dont `RECOLTE` à ~ 40 % en fin de saison | vérifier avec `explain` les statuts réellement filtrés ; ne garder l'index que s'il sert un statut rare | moins d'écriture à chaque changement de statut |
| Disponibilité d'une ressource : vérification puis écriture, sans verrou ([02 §2.7](02-schema-nosql.md)) | collection de réservations `{ressourceId, jour}` avec index unique | double réservation impossible même en concurrence |
| Les temps sont mesurés client et serveur sur la même machine | rejouer `mesures/mesurer.js` sur l'instance Atlas de production | temps réseau réels |

### Reproduire les mesures

```bash
# MongoDB jetable, jamais la base de l'application
mongod --port 27019 --dbpath <dossier-temporaire>
mongosh mongodb://localhost:27019 docs/conception/mesures/generer.js      # ~ 15 s
SORTIE=resultats.json mongosh mongodb://localhost:27019 docs/conception/mesures/mesurer.js
mongosh mongodb://localhost:27019 docs/conception/mesures/complement.js
```
