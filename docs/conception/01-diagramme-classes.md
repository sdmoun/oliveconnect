# Diagramme de classes — OliveConnect

Périmètre retenu : gestion des collectes/vergers (+ carte interactive), alertes
terrain, gestion des ressources, tableau de bord des performances.

```mermaid
classDiagram
    direction LR

    %% ===================== UTILISATEURS =====================
    class Utilisateur {
      <<abstract>>
      +String id
      +String nom
      +String prenom
      +String email
      +String motDePasseHash
      +String telephone
      +boolean actif
      +StatutCompte statutCompte
      +boolean visiteGuideeVue
      +Date dateCreation
    }
    class Agriculteur {
      +String cin
      +String adresse
    }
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

    class RoleUtilisateur {
      <<enumeration>>
      AGRICULTEUR
      RESPONSABLE_COLLECTE
      CHEF_EQUIPE
      RESPONSABLE_LOGISTIQUE
      RESPONSABLE_PRESSOIR
      ADMINISTRATEUR
    }
    Utilisateur --> RoleUtilisateur : role
    class StatutCompte {
      <<enumeration>>
      EN_ATTENTE
      VALIDE
      REFUSE
    }
    Utilisateur --> StatutCompte : statutCompte

    %% ===================== VERGERS =====================
    class Verger {
      +String id
      +String nom
      +GeoPoint localisation
      +double superficie
      +StatutVerger statut
      +double niveauMaturite
      +Date dateDerniereMesureMaturite
      +Date dateCreation
    }
    class Parcelle {
      +String id
      +String nom
      +double superficie
      +int nombreArbres
      +double niveauMaturite
    }
    class VarieteOlive {
      +String id
      +String nom
      +String typeHuile
      +String periodeMaturiteTypique
    }
    class StatutVerger {
      <<enumeration>>
      EN_ATTENTE
      MATURITE_OPTIMALE
      EN_COURS_RECOLTE
      RECOLTE
      PROBLEME_SIGNALE
    }

    Agriculteur "1" --> "0..*" Verger : possède
    Verger "1" *-- "1..*" Parcelle : compose
    Parcelle "0..*" --> "1" VarieteOlive : plantée en
    Verger --> StatutVerger : statut

    %% ===================== ALERTES =====================
    class AlerteVerger {
      +String id
      +TypeAlerte type
      +String description
      +GeoPoint geolocalisation
      +StatutAlerte statut
      +Date dateSignalement
      +Date dateTraitement
    }
    class TypeAlerte {
      <<enumeration>>
      MATURITE_OPTIMALE
      PLUIE
      RAVAGEUR
      AUTRE
    }
    class StatutAlerte {
      <<enumeration>>
      NOUVELLE
      EN_COURS_TRAITEMENT
      TRAITEE
      IGNOREE
    }

    Verger "1" --> "0..*" AlerteVerger : fait l'objet de
    Agriculteur "1" --> "0..*" AlerteVerger : signale
    ResponsableCollecte "0..1" --> "0..*" AlerteVerger : traite
    AlerteVerger --> TypeAlerte : type
    AlerteVerger --> StatutAlerte : statut

    %% ===================== RECOLTES / TOURNEES =====================
    class Recolte {
      +String id
      +TypeRecolte type
      +StatutRecolte statut
      +Date dateSouhaitee
      +double quantiteEstimee
      +double quantiteRecoltee
      +String commentaire
      +Date dateCreation
      +Date dateModification
    }
    class TypeRecolte {
      <<enumeration>>
      PLANIFIEE
      URGENTE
    }
    class StatutRecolte {
      <<enumeration>>
      DEMANDEE
      VALIDEE
      PLANIFIEE
      EN_COURS
      TERMINEE
      ANNULEE
    }

    Agriculteur "1" --> "0..*" Recolte : déclare
    Verger "1" --> "0..*" Recolte : concerne
    Recolte --> TypeRecolte : type
    Recolte --> StatutRecolte : statut

    class Tournee {
      +String id
      +Date dateTournee
      +StatutTournee statut
      +double avancement
      +double quantiteTotaleRecoltee
      +Date dateDebut
      +Date dateFin
    }
    class StatutTournee {
      <<enumeration>>
      PLANIFIEE
      EN_COURS
      TERMINEE
      ANNULEE
    }

    ResponsableCollecte "1" --> "0..*" Tournee : planifie
    ChefEquipeRecolte "1" --> "0..*" Tournee : supervise
    ChefEquipeRecolte ..> Verger : met à jour le statut (vergers de sa tournée en cours)
    Tournee "1" --> "1..*" Recolte : regroupe
    Tournee --> StatutTournee : statut

    %% ===================== RESSOURCES =====================
    class Ressource {
      <<abstract>>
      +String id
      +String libelle
      +TypeRessource type
      +StatutRessource statut
    }
    class Ouvrier {
      +String specialite
    }
    class Tracteur {
      +String immatriculation
    }
    class Benne {
      +double capaciteKg
    }
    class Materiel {
      +String nature
      +int quantiteDisponible
    }
    class TypeRessource {
      <<enumeration>>
      OUVRIER
      TRACTEUR
      BENNE
      MATERIEL
    }
    class StatutRessource {
      <<enumeration>>
      DISPONIBLE
      MAINTENANCE
      INDISPONIBLE
    }

    Ressource <|-- Ouvrier
    Ressource <|-- Tracteur
    Ressource <|-- Benne
    Ressource <|-- Materiel
    Ressource --> TypeRessource : type
    Ressource --> StatutRessource : statut
    ResponsableLogistique "1" --> "0..*" Ressource : gère

    class AffectationRessource {
      +String id
      +Date creneauDebut
      +Date creneauFin
    }
    Tournee "1" *-- "0..*" AffectationRessource : mobilise
    AffectationRessource "0..*" --> "1" Ressource : concerne

    %% ===================== PRESSOIR =====================
    class Pressoir {
      +String id
      +String nom
      +GeoPoint localisation
      +double capaciteJournaliere
    }
    class ChargePressoir {
      +String id
      +Date jour
      +double poidsRecu
      +Double capaciteAnnoncee
      +String motifCapacite
    }
    class ReceptionPressoir {
      +String id
      +double poids
      +QualiteOlive qualite
      +Date dateReception
    }
    class QualiteOlive {
      <<enumeration>>
      EXTRA
      COURANTE
      LAMPANTE
    }

    ResponsablePressoir "1" --> "1" Pressoir : gère
    Tournee "1" --> "0..*" ReceptionPressoir : livre
    Pressoir "1" --> "0..*" ReceptionPressoir : enregistre
    ReceptionPressoir "0..*" --> "1" Ressource : benne pesée
    ResponsablePressoir "1" --> "0..*" ReceptionPressoir : pèse
    Pressoir "1" --> "0..*" ChargePressoir : charge du jour
    ReceptionPressoir --> QualiteOlive : qualite

    %% ===================== NOTIFICATIONS =====================
    class Notification {
      +String id
      +String message
      +String typeEvenement
      +boolean lue
      +Date dateEnvoi
    }
    Utilisateur "1" --> "0..*" Notification : reçoit

    %% ===================== DONNEES EXTERNES =====================
    class DonneeMeteo {
      +String id
      +Date date
      +double temperature
      +double pluviometrieMm
      +double humidite
    }
    class DonneeCapteurMaturite {
      +String id
      +Date date
      +double niveauMaturiteMesure
      +String capteurId
    }
    Verger "1" --> "0..*" DonneeMeteo : expose
    Verger "1" --> "0..*" DonneeCapteurMaturite : expose

    %% ===================== TABLEAU DE BORD =====================
    class StatistiqueAgregee {
      +String id
      +TypeStatistique type
      +String cibleId
      +String periode
      +Date calculeLe
      +double quantiteRecoltee
      +double quantiteEstimee
      +int nbRecoltes
      +double rendementMoyen
      +double delaiMoyenCollecteHeures
      +int nbTourneesTerminees
      +double poidsRecu
      +int nbBennes
      +double tauxRemplissageBennes
      +Map repartitionQualite
      +double capaciteCumulee
      +double tauxUtilisationCapacite
    }
    class TypeStatistique {
      <<enumeration>>
      VERGER
      GLOBAL
      PRESSOIR
    }
    StatistiqueAgregee --> TypeStatistique
    Verger "1" --> "0..*" StatistiqueAgregee : agrège (type VERGER)
    Pressoir "1" --> "0..*" StatistiqueAgregee : agrège (type PRESSOIR)
```

## Notes de lecture

- `Utilisateur` est une classe abstraite : chaque sous-type correspond à un
  profil métier de la section IV du cahier des charges.
- `AffectationRessource` est une **classe-association en composition** avec
  `Tournee` (`Tournee "1" *-- "0..*" AffectationRessource`) : elle porte la
  période d'affectation d'une ressource à une tournée, n'existe pas en dehors
  de sa tournée, et son nombre est borné (quelques ressources par tournée) —
  c'est la traduction directe du motif « classe d'association » (cours,
  diapo 15) et de la règle R2 ([03-regles-transformation.md](03-regles-transformation.md)).
  Sa relation vers `Ressource`, elle, reste une **référence** simple
  (`AffectationRessource "0..*" --> "1" Ressource`) : une ressource a un cycle
  de vie indépendant et est partagée entre plusieurs tournées dans le temps.
- `Verger *-- "1..*" Parcelle` reste une **composition** au niveau conceptuel
  (une parcelle n'existe pas sans son verger), mais elle n'est **pas
  bornée** : un verger peut compter des centaines de parcelles. Elle est
  donc traduite par une **référence** (collection `parcelles`, `vergerId`
  dans chaque parcelle) et non par un embarquement — voir le contre-exemple
  de la règle R2 dans [03-regles-transformation.md](03-regles-transformation.md).
  Le diagramme donne les cardinalités ; ce sont les volumes et les requêtes
  qui tranchent (cours, diapo 18).
- `DonneeMeteo` et `DonneeCapteurMaturite` matérialisent les flux externes
  simulés (section III.2 du sujet) — volumétrie élevée, écritures en continu,
  c'est le principal argument justifiant le choix NoSQL (cf.
  [02-schema-nosql.md](02-schema-nosql.md)).
- `StatistiqueAgregee` matérialise le tableau de bord : elle n'est pas saisie
  manuellement mais recalculée périodiquement (cf. règle de transformation
  R7 dans [03-regles-transformation.md](03-regles-transformation.md)). Elle a
  trois formes selon `type` (motif polymorphe) : un verger, un pressoir, ou
  toute l'exploitation (`GLOBAL`) sur un mois ; seuls les attributs de sa
  forme sont renseignés.
