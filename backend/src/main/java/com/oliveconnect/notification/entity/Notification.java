package com.oliveconnect.notification.entity;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "notifications")
@CompoundIndexes({
        @CompoundIndex(name = "destinataire_lue_idx", def = "{'destinataireId': 1, 'lue': 1}"),
        @CompoundIndex(name = "destinataire_date_idx", def = "{'destinataireId': 1, 'dateEnvoi': -1}")
})
public class Notification {

    @Id
    private String id;

    private String destinataireId;

    private String typeEvenement;
    private String message;
    private boolean lue = false;

    /** Index TTL (règle R9) : purge automatique 90 jours après dateEnvoi. */
    @Indexed(name = "dateEnvoi_ttl_idx", expireAfterSeconds = 7776000)
    @CreatedDate
    private Instant dateEnvoi;

    public Notification() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getDestinataireId() {
        return destinataireId;
    }

    public void setDestinataireId(String destinataireId) {
        this.destinataireId = destinataireId;
    }

    public String getTypeEvenement() {
        return typeEvenement;
    }

    public void setTypeEvenement(String typeEvenement) {
        this.typeEvenement = typeEvenement;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public boolean isLue() {
        return lue;
    }

    public void setLue(boolean lue) {
        this.lue = lue;
    }

    public Instant getDateEnvoi() {
        return dateEnvoi;
    }

    public void setDateEnvoi(Instant dateEnvoi) {
        this.dateEnvoi = dateEnvoi;
    }
}
