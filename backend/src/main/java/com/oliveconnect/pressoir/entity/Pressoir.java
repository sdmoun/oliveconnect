package com.oliveconnect.pressoir.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "pressoirs")
public class Pressoir {

    @Id
    private String id;

    private String nom;
    private GeoJsonPoint localisation;
    /** Kilogrammes d'olives que le pressoir peut recevoir par jour (le compteur du jour est dans chargesPressoir). */
    private double capaciteJournaliere;
    private String responsablePressoirId;

    public Pressoir() {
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

    public GeoJsonPoint getLocalisation() {
        return localisation;
    }

    public void setLocalisation(GeoJsonPoint localisation) {
        this.localisation = localisation;
    }

    public double getCapaciteJournaliere() {
        return capaciteJournaliere;
    }

    public void setCapaciteJournaliere(double capaciteJournaliere) {
        this.capaciteJournaliere = capaciteJournaliere;
    }

    public String getResponsablePressoirId() {
        return responsablePressoirId;
    }

    public void setResponsablePressoirId(String responsablePressoirId) {
        this.responsablePressoirId = responsablePressoirId;
    }
}
