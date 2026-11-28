package com.oliveconnect.variete.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "varietesOlive")
public class VarieteOlive {

    @Id
    private String id;

    private String nom;
    private String typeHuile;
    private String periodeMaturiteTypique;

    public VarieteOlive() {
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

    public String getTypeHuile() {
        return typeHuile;
    }

    public void setTypeHuile(String typeHuile) {
        this.typeHuile = typeHuile;
    }

    public String getPeriodeMaturiteTypique() {
        return periodeMaturiteTypique;
    }

    public void setPeriodeMaturiteTypique(String periodeMaturiteTypique) {
        this.periodeMaturiteTypique = periodeMaturiteTypique;
    }
}
