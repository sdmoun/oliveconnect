package com.oliveconnect.donneeexterne.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.TimeSeries;
import org.springframework.data.mongodb.core.timeseries.Granularity;

import java.time.Instant;

/**
 * Collection time series (règle R8) : flux météo externe simulé, forte
 * fréquence d'écriture pendant la récolte.
 */
@Document(collection = "donneesMeteo")
@TimeSeries(timeField = "date", metaField = "vergerId", granularity = Granularity.HOURS)
public class DonneeMeteo {

    @Id
    private String id;

    private String vergerId;
    private Instant date;
    private double temperature;
    private double pluviometrieMm;
    private double humidite;

    public DonneeMeteo() {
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

    public double getTemperature() {
        return temperature;
    }

    public void setTemperature(double temperature) {
        this.temperature = temperature;
    }

    public double getPluviometrieMm() {
        return pluviometrieMm;
    }

    public void setPluviometrieMm(double pluviometrieMm) {
        this.pluviometrieMm = pluviometrieMm;
    }

    public double getHumidite() {
        return humidite;
    }

    public void setHumidite(double humidite) {
        this.humidite = humidite;
    }
}
