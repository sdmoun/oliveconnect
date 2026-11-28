package com.oliveconnect.utilisateur.entity;

/**
 * Sous-document portant les attributs spécifiques à chaque rôle
 * (règle de transformation R5 : collection unique + discriminant).
 */
public class ProfilUtilisateur {

    private String cin;
    private String adresse;
    private String pressoirId;

    public ProfilUtilisateur() {
    }

    public String getCin() {
        return cin;
    }

    public void setCin(String cin) {
        this.cin = cin;
    }

    public String getAdresse() {
        return adresse;
    }

    public void setAdresse(String adresse) {
        this.adresse = adresse;
    }

    public String getPressoirId() {
        return pressoirId;
    }

    public void setPressoirId(String pressoirId) {
        this.pressoirId = pressoirId;
    }
}
