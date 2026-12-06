package com.oliveconnect.ressource.service;

import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.common.exception.RequeteInvalideException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Attributs propres à chaque sous-classe de Ressource (diagramme de classes : Ouvrier,
 * Tracteur, Benne, Materiel), stockés dans le sous-document attributsSpecifiques de la
 * collection unique « ressources » (motif polymorphe, cours diapo 19). MongoDB ne
 * contraignant pas ce sous-document, c'est ici qu'on garantit que chaque type porte
 * ses attributs, et seulement les siens.
 */
final class AttributsRessource {

    static final String SPECIALITE = "specialite";
    static final String IMMATRICULATION = "immatriculation";
    static final String CAPACITE_KG = "capaciteKg";
    static final String NATURE = "nature";
    static final String QUANTITE_DISPONIBLE = "quantiteDisponible";

    private static final Map<TypeRessource, Set<String>> AUTORISES = Map.of(
            TypeRessource.OUVRIER, Set.of(SPECIALITE),
            TypeRessource.TRACTEUR, Set.of(IMMATRICULATION),
            TypeRessource.BENNE, Set.of(CAPACITE_KG),
            TypeRessource.MATERIEL, Set.of(NATURE, QUANTITE_DISPONIBLE));

    private AttributsRessource() {
    }

    /** Attributs validés et normalisés (chaînes nettoyées, nombres typés) ; lève 400 sinon. */
    static Map<String, Object> valider(TypeRessource type, Map<String, Object> attributs) {
        Map<String, Object> source = attributs != null ? attributs : Map.of();
        for (String cle : source.keySet()) {
            if (!AUTORISES.get(type).contains(cle)) {
                throw new RequeteInvalideException("Attribut « " + cle + " » inconnu pour une ressource " + type);
            }
        }
        Map<String, Object> resultat = new LinkedHashMap<>();
        switch (type) {
            case OUVRIER -> texteFacultatif(source, SPECIALITE, 60, resultat);
            case TRACTEUR -> texteFacultatif(source, IMMATRICULATION, 20, resultat);
            case BENNE -> {
                // Utilisée par le tableau de bord (taux de remplissage des bennes) : obligatoire.
                if (!(source.get(CAPACITE_KG) instanceof Number capacite) || capacite.doubleValue() <= 0) {
                    throw new RequeteInvalideException("Une benne doit avoir une capacité (kg) positive");
                }
                resultat.put(CAPACITE_KG, capacite.doubleValue());
            }
            case MATERIEL -> {
                texteFacultatif(source, NATURE, 40, resultat);
                if (!resultat.containsKey(NATURE)) {
                    throw new RequeteInvalideException("Précisez la nature du matériel (filet, vibrateur…)");
                }
                Object quantite = source.get(QUANTITE_DISPONIBLE);
                if (!(quantite instanceof Number nombre) || nombre.doubleValue() < 1
                        || nombre.doubleValue() != Math.rint(nombre.doubleValue())) {
                    throw new RequeteInvalideException("La quantité de matériel doit être un entier d'au moins 1");
                }
                resultat.put(QUANTITE_DISPONIBLE, nombre.intValue());
            }
        }
        return resultat;
    }

    private static void texteFacultatif(Map<String, Object> source, String cle, int longueurMax,
                                        Map<String, Object> resultat) {
        Object valeur = source.get(cle);
        if (valeur == null || valeur.toString().isBlank()) {
            return;
        }
        String texte = valeur.toString().strip();
        if (texte.length() > longueurMax) {
            throw new RequeteInvalideException("« " + cle + " » : " + longueurMax + " caractères au plus");
        }
        resultat.put(cle, texte);
    }
}
