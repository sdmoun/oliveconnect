package com.oliveconnect.ressource.entity;

import org.springframework.data.annotation.Id;

import java.time.Instant;

/**
 * Sous-document embarqué (règle R2) : petite liste bornée par ressource.
 */
public class CreneauDisponibilite {

    @Id
    private String id;
    private Instant debut;
    private Instant fin;
    private String statut;
    private String tourneeId;

    public CreneauDisponibilite() {
    }

    public CreneauDisponibilite(String id, Instant debut, Instant fin, String statut, String tourneeId) {
        this.id = id;
        this.debut = debut;
        this.fin = fin;
        this.statut = statut;
        this.tourneeId = tourneeId;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Instant getDebut() {
        return debut;
    }

    public void setDebut(Instant debut) {
        this.debut = debut;
    }

    public Instant getFin() {
        return fin;
    }

    public void setFin(Instant fin) {
        this.fin = fin;
    }

    public String getStatut() {
        return statut;
    }

    public void setStatut(String statut) {
        this.statut = statut;
    }

    public String getTourneeId() {
        return tourneeId;
    }

    public void setTourneeId(String tourneeId) {
        this.tourneeId = tourneeId;
    }
}
