package com.oliveconnect.alerte.entity;

import org.springframework.data.mongodb.core.geo.GeoJsonPoint;

/**
 * Instantané dénormalisé du verger (règle R4) : affichage de la carte des
 * alertes sans jointure sur la collection vergers.
 */
public class VergerSnapshot {

    private String nom;
    private GeoJsonPoint localisation;

    public VergerSnapshot() {
    }

    public VergerSnapshot(String nom, GeoJsonPoint localisation) {
        this.nom = nom;
        this.localisation = localisation;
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
}
