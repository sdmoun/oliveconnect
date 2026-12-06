package com.oliveconnect.statistique.entity;

/** Discriminant du motif polymorphe de statistiquesAgregees : la forme du document dépend du type. */
public enum TypeStatistique {
    /** Un verger sur un mois : rendement, délai de collecte, kg récoltés/estimés. */
    VERGER,
    /** Toute l'exploitation sur un mois : chiffres clés et répartition par qualité. */
    GLOBAL,
    /** Un pressoir sur un mois : kg reçus, bennes, qualité, utilisation de la capacité. */
    PRESSOIR
}
