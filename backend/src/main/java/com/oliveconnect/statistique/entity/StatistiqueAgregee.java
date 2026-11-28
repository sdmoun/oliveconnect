package com.oliveconnect.statistique.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Vue matérialisée du tableau de bord (règle R7) : recalculée par le job
 * planifié {@link StatistiqueAggregationService}, jamais interrogée en
 * agrégation live depuis l'UI.
 */
@Document(collection = "statistiquesAgregees")
@CompoundIndex(name = "verger_periode_idx", def = "{'vergerId': 1, 'periode': 1}", unique = true)
public class StatistiqueAgregee {

    public static final String GLOBAL_PRESSOIRS = "GLOBAL_PRESSOIRS";

    @Id
    private String id;

    private String vergerId;

    @Indexed
    private String periode;

    private Double rendementMoyen;
    private Double delaiMoyenCollecteHeures;
    private Double tauxRemplissageBennes;

    private Instant calculeLe;

    public StatistiqueAgregee() {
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

    public String getPeriode() {
        return periode;
    }

    public void setPeriode(String periode) {
        this.periode = periode;
    }

    public Double getRendementMoyen() {
        return rendementMoyen;
    }

    public void setRendementMoyen(Double rendementMoyen) {
        this.rendementMoyen = rendementMoyen;
    }

    public Double getDelaiMoyenCollecteHeures() {
        return delaiMoyenCollecteHeures;
    }

    public void setDelaiMoyenCollecteHeures(Double delaiMoyenCollecteHeures) {
        this.delaiMoyenCollecteHeures = delaiMoyenCollecteHeures;
    }

    public Double getTauxRemplissageBennes() {
        return tauxRemplissageBennes;
    }

    public void setTauxRemplissageBennes(Double tauxRemplissageBennes) {
        this.tauxRemplissageBennes = tauxRemplissageBennes;
    }

    public Instant getCalculeLe() {
        return calculeLe;
    }

    public void setCalculeLe(Instant calculeLe) {
        this.calculeLe = calculeLe;
    }
}
