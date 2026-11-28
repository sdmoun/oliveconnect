package com.oliveconnect.tournee.entity;

import com.oliveconnect.common.enums.TypeRessource;

import java.time.Instant;

/**
 * Classe-association Tournee <-> Ressource, embarquée dans Tournee
 * (règle R2 : liste bornée, toujours lue avec la tournée).
 */
public class AffectationRessource {

    private String ressourceId;
    private TypeRessource type;
    private Instant creneauDebut;
    private Instant creneauFin;

    public AffectationRessource() {
    }

    public AffectationRessource(String ressourceId, TypeRessource type, Instant creneauDebut, Instant creneauFin) {
        this.ressourceId = ressourceId;
        this.type = type;
        this.creneauDebut = creneauDebut;
        this.creneauFin = creneauFin;
    }

    public String getRessourceId() {
        return ressourceId;
    }

    public void setRessourceId(String ressourceId) {
        this.ressourceId = ressourceId;
    }

    public TypeRessource getType() {
        return type;
    }

    public void setType(TypeRessource type) {
        this.type = type;
    }

    public Instant getCreneauDebut() {
        return creneauDebut;
    }

    public void setCreneauDebut(Instant creneauDebut) {
        this.creneauDebut = creneauDebut;
    }

    public Instant getCreneauFin() {
        return creneauFin;
    }

    public void setCreneauFin(Instant creneauFin) {
        this.creneauFin = creneauFin;
    }
}
