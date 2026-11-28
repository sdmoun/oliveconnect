package com.oliveconnect.recolte.entity;

import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.common.enums.TypeRecolte;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "recoltes")
@CompoundIndexes({
        @CompoundIndex(name = "statut_date_idx", def = "{'statut': 1, 'dateSouhaitee': 1}")
})
public class Recolte {

    @Id
    private String id;

    @Indexed
    private String vergerId;

    @Indexed
    private String agriculteurId;

    private TypeRecolte type;

    @Indexed
    private StatutRecolte statut = StatutRecolte.DEMANDEE;

    private Instant dateSouhaitee;
    private double quantiteEstimee;
    private Double quantiteRecoltee;

    private String tourneeId;
    private String commentaire;

    @CreatedDate
    private Instant dateCreation;

    @LastModifiedDate
    private Instant dateModification;

    public Recolte() {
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

    public String getAgriculteurId() {
        return agriculteurId;
    }

    public void setAgriculteurId(String agriculteurId) {
        this.agriculteurId = agriculteurId;
    }

    public TypeRecolte getType() {
        return type;
    }

    public void setType(TypeRecolte type) {
        this.type = type;
    }

    public StatutRecolte getStatut() {
        return statut;
    }

    public void setStatut(StatutRecolte statut) {
        this.statut = statut;
    }

    public Instant getDateSouhaitee() {
        return dateSouhaitee;
    }

    public void setDateSouhaitee(Instant dateSouhaitee) {
        this.dateSouhaitee = dateSouhaitee;
    }

    public double getQuantiteEstimee() {
        return quantiteEstimee;
    }

    public void setQuantiteEstimee(double quantiteEstimee) {
        this.quantiteEstimee = quantiteEstimee;
    }

    public Double getQuantiteRecoltee() {
        return quantiteRecoltee;
    }

    public void setQuantiteRecoltee(Double quantiteRecoltee) {
        this.quantiteRecoltee = quantiteRecoltee;
    }

    public String getTourneeId() {
        return tourneeId;
    }

    public void setTourneeId(String tourneeId) {
        this.tourneeId = tourneeId;
    }

    public String getCommentaire() {
        return commentaire;
    }

    public void setCommentaire(String commentaire) {
        this.commentaire = commentaire;
    }

    public Instant getDateCreation() {
        return dateCreation;
    }

    public void setDateCreation(Instant dateCreation) {
        this.dateCreation = dateCreation;
    }

    public Instant getDateModification() {
        return dateModification;
    }

    public void setDateModification(Instant dateModification) {
        this.dateModification = dateModification;
    }
}
