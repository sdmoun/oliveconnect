package com.oliveconnect.donneeexterne.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.TimeSeries;
import org.springframework.data.mongodb.core.timeseries.Granularity;

import java.time.Instant;

@Document(collection = "donneesCapteurMaturite")
@TimeSeries(timeField = "date", metaField = "vergerId", granularity = Granularity.HOURS)
public class DonneeCapteurMaturite {

    @Id
    private String id;

    private String vergerId;
    private Instant date;
    private double niveauMaturiteMesure;
    private String capteurId;

    public DonneeCapteurMaturite() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getVergerId() {
        return vergerId;
    }

    public void setVergerId(String vergerId) {
        this.vergerId = vergerId;
    }

    public Instant getDate() {
        return date;
    }

    public void setDate(Instant date) {
        this.date = date;
    }

    public double getNiveauMaturiteMesure() {
        return niveauMaturiteMesure;
    }

    public void setNiveauMaturiteMesure(double niveauMaturiteMesure) {
        this.niveauMaturiteMesure = niveauMaturiteMesure;
    }

    public String getCapteurId() {
        return capteurId;
    }

    public void setCapteurId(String capteurId) {
        this.capteurId = capteurId;
    }
}
