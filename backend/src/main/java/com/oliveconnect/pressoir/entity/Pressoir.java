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
    private double capaciteTotale;
    private double capaciteDisponible;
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

    public double getCapaciteTotale() {
        return capaciteTotale;
    }

    public void setCapaciteTotale(double capaciteTotale) {
        this.capaciteTotale = capaciteTotale;
    }

    public double getCapaciteDisponible() {
        return capaciteDisponible;
    }

    public void setCapaciteDisponible(double capaciteDisponible) {
        this.capaciteDisponible = capaciteDisponible;
    }

    public String getResponsablePressoirId() {
        return responsablePressoirId;
    }

    public void setResponsablePressoirId(String responsablePressoirId) {
        this.responsablePressoirId = responsablePressoirId;
    }
}
