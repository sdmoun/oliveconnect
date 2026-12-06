package com.oliveconnect.statistique.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

/**
 * Vue matérialisée du tableau de bord (règle R7) : recalculée par le job
 * planifié StatistiqueAggregationService, jamais interrogée en agrégation live
 * depuis l'UI.
 *
 * Motif polymorphe (cours, motifs de conception) : une seule collection, trois
 * formes de documents selon {@code type} (VERGER, GLOBAL, PRESSOIR). Les champs
 * qui ne concernent pas un type sont simplement absents du document. Une seule
 * collection parce que l'écran lit en une requête tout ce qui concerne un mois
 * ({periode: 1}), quel que soit le type.
 *
 * Clé : (type, cibleId, periode) — cibleId = id du verger, id du pressoir, ou
 * "GLOBAL". Index unique {type, cibleId, periode} : sert l'upsert du job et la
 * tendance d'une cible sur plusieurs mois (égalité sur type et cibleId, puis
 * intervalle sur periode : règle ESR).
 */
@Document(collection = "statistiquesAgregees")
@CompoundIndex(name = "type_cible_periode_unique", def = "{'type': 1, 'cibleId': 1, 'periode': 1}", unique = true)
public class StatistiqueAgregee {

    public static final String CIBLE_GLOBALE = "GLOBAL";

    @Id
    private String id;
    private TypeStatistique type;
    private String cibleId;
    @Indexed
    private String periode;
    private Instant calculeLe;

    // VERGER et GLOBAL : récoltes terminées dans le mois
    private Double quantiteRecoltee;
    private Double quantiteEstimee;
    private Integer nbRecoltes;
    private Double rendementMoyen;
    private Double delaiMoyenCollecteHeures;

    // GLOBAL
    private Integer nbTourneesTerminees;

    // GLOBAL et PRESSOIR : réceptions du mois
    private Double poidsRecu;
    private Integer nbBennes;
    private Double tauxRemplissageBennes;
    /** kg reçus par qualité (EXTRA, COURANTE, LAMPANTE). */
    private Map<String, Double> repartitionQualite;

    // PRESSOIR
    /** Somme des capacités journalières (annoncées, sinon habituelle) des jours écoulés du mois. */
    private Double capaciteCumulee;
    private Double tauxUtilisationCapacite;

    public StatistiqueAgregee() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public TypeStatistique getType() { return type; }
    public void setType(TypeStatistique type) { this.type = type; }
    public String getCibleId() { return cibleId; }
    public void setCibleId(String cibleId) { this.cibleId = cibleId; }
    public String getPeriode() { return periode; }
    public void setPeriode(String periode) { this.periode = periode; }
    public Instant getCalculeLe() { return calculeLe; }
    public void setCalculeLe(Instant calculeLe) { this.calculeLe = calculeLe; }
    public Double getQuantiteRecoltee() { return quantiteRecoltee; }
    public void setQuantiteRecoltee(Double quantiteRecoltee) { this.quantiteRecoltee = quantiteRecoltee; }
    public Double getQuantiteEstimee() { return quantiteEstimee; }
    public void setQuantiteEstimee(Double quantiteEstimee) { this.quantiteEstimee = quantiteEstimee; }
    public Integer getNbRecoltes() { return nbRecoltes; }
    public void setNbRecoltes(Integer nbRecoltes) { this.nbRecoltes = nbRecoltes; }
    public Double getRendementMoyen() { return rendementMoyen; }
    public void setRendementMoyen(Double rendementMoyen) { this.rendementMoyen = rendementMoyen; }
    public Double getDelaiMoyenCollecteHeures() { return delaiMoyenCollecteHeures; }
    public void setDelaiMoyenCollecteHeures(Double delaiMoyenCollecteHeures) { this.delaiMoyenCollecteHeures = delaiMoyenCollecteHeures; }
    public Integer getNbTourneesTerminees() { return nbTourneesTerminees; }
    public void setNbTourneesTerminees(Integer nbTourneesTerminees) { this.nbTourneesTerminees = nbTourneesTerminees; }
    public Double getPoidsRecu() { return poidsRecu; }
    public void setPoidsRecu(Double poidsRecu) { this.poidsRecu = poidsRecu; }
    public Integer getNbBennes() { return nbBennes; }
    public void setNbBennes(Integer nbBennes) { this.nbBennes = nbBennes; }
    public Double getTauxRemplissageBennes() { return tauxRemplissageBennes; }
    public void setTauxRemplissageBennes(Double tauxRemplissageBennes) { this.tauxRemplissageBennes = tauxRemplissageBennes; }
    public Map<String, Double> getRepartitionQualite() { return repartitionQualite; }
    public void setRepartitionQualite(Map<String, Double> repartitionQualite) { this.repartitionQualite = repartitionQualite; }
    public Double getCapaciteCumulee() { return capaciteCumulee; }
    public void setCapaciteCumulee(Double capaciteCumulee) { this.capaciteCumulee = capaciteCumulee; }
    public Double getTauxUtilisationCapacite() { return tauxUtilisationCapacite; }
    public void setTauxUtilisationCapacite(Double tauxUtilisationCapacite) { this.tauxUtilisationCapacite = tauxUtilisationCapacite; }
}
