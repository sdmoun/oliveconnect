package com.oliveconnect.verger.entity;

/**
 * Instantané dénormalisé de VarieteOlive (règle R4) : évite une jointure
 * pour afficher la variété d'une parcelle sur la carte interactive.
 */
public class VarieteSnapshot {

    private String varieteId;
    private String nom;

    public VarieteSnapshot() {
    }

    public VarieteSnapshot(String varieteId, String nom) {
        this.varieteId = varieteId;
        this.nom = nom;
    }

    public String getVarieteId() {
        return varieteId;
    }

    public void setVarieteId(String varieteId) {
        this.varieteId = varieteId;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }
}
