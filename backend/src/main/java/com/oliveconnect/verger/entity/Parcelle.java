package com.oliveconnect.verger.entity;

import org.springframework.data.annotation.Id;

/**
 * Sous-document embarqué dans Verger (règle R2) : cardinalité bornée,
 * toujours consultée avec son verger parent.
 */
public class Parcelle {

    @Id
    private String id;

    private String nom;
    private double superficie;
    private int nombreArbres;
    private double niveauMaturite;
    private VarieteSnapshot variete;

    public Parcelle() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public double getSuperficie() {
        return superficie;
    }

    public void setSuperficie(double superficie) {
        this.superficie = superficie;
    }

    public int getNombreArbres() {
        return nombreArbres;
    }

    public void setNombreArbres(int nombreArbres) {
        this.nombreArbres = nombreArbres;
    }

    public double getNiveauMaturite() {
        return niveauMaturite;
    }

    public void setNiveauMaturite(double niveauMaturite) {
        this.niveauMaturite = niveauMaturite;
    }

    public VarieteSnapshot getVariete() {
        return variete;
    }

    public void setVariete(VarieteSnapshot variete) {
        this.variete = variete;
    }
}
