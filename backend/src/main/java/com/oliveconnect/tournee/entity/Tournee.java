package com.oliveconnect.tournee.entity;

import com.oliveconnect.common.enums.StatutTournee;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Document(collection = "tournees")
@CompoundIndexes({
        @CompoundIndex(name = "statut_date_idx", def = "{'statut': 1, 'dateTournee': 1}"),
        @CompoundIndex(name = "ressource_date_idx", def = "{'ressourcesAffectees.ressourceId': 1, 'dateTournee': 1}")
})
public class Tournee {

    @Id
    private String id;

    @Indexed
    private Instant dateTournee;

    private String responsableCollecteId;

    @Indexed
    private String chefEquipeId;

    private StatutTournee statut = StatutTournee.PLANIFIEE;

    private List<String> recolteIds = new ArrayList<>();
    private List<AffectationRessource> ressourcesAffectees = new ArrayList<>();

    private double avancement;
    private double quantiteTotaleRecoltee;

    private Instant dateDebut;
    private Instant dateFin;

    public Tournee() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Instant getDateTournee() {
        return dateTournee;
    }

    public void setDateTournee(Instant dateTournee) {
        this.dateTournee = dateTournee;
    }

    public String getResponsableCollecteId() {
        return responsableCollecteId;
    }

    public void setResponsableCollecteId(String responsableCollecteId) {
        this.responsableCollecteId = responsableCollecteId;
    }

    public String getChefEquipeId() {
        return chefEquipeId;
    }

    public void setChefEquipeId(String chefEquipeId) {
        this.chefEquipeId = chefEquipeId;
    }

    public StatutTournee getStatut() {
        return statut;
    }

    public void setStatut(StatutTournee statut) {
        this.statut = statut;
    }

    public List<String> getRecolteIds() {
        return recolteIds;
    }

    public void setRecolteIds(List<String> recolteIds) {
        this.recolteIds = recolteIds;
    }

    public List<AffectationRessource> getRessourcesAffectees() {
        return ressourcesAffectees;
    }

    public void setRessourcesAffectees(List<AffectationRessource> ressourcesAffectees) {
        this.ressourcesAffectees = ressourcesAffectees;
    }

    public double getAvancement() {
        return avancement;
    }

    public void setAvancement(double avancement) {
        this.avancement = avancement;
    }

    public double getQuantiteTotaleRecoltee() {
        return quantiteTotaleRecoltee;
    }

    public void setQuantiteTotaleRecoltee(double quantiteTotaleRecoltee) {
        this.quantiteTotaleRecoltee = quantiteTotaleRecoltee;
    }

    public Instant getDateDebut() {
        return dateDebut;
    }

    public void setDateDebut(Instant dateDebut) {
        this.dateDebut = dateDebut;
    }

    public Instant getDateFin() {
        return dateFin;
    }

    public void setDateFin(Instant dateFin) {
        this.dateFin = dateFin;
    }
}
