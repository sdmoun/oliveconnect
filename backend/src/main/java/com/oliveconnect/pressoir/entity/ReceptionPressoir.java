package com.oliveconnect.pressoir.entity;

import com.oliveconnect.common.enums.QualiteOlive;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "receptionsPressoir")
@CompoundIndexes({
        @CompoundIndex(name = "pressoir_date_idx", def = "{'pressoirId': 1, 'dateReception': -1}")
})
public class ReceptionPressoir {

    @Id
    private String id;

    @Indexed
    private String tourneeId;

    private String pressoirId;
    private String benneRessourceId;
    private double poids;
    private QualiteOlive qualite;

    @CreatedDate
    private Instant dateReception;

    private String responsablePressoirId;

    public ReceptionPressoir() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTourneeId() {
        return tourneeId;
    }

    public void setTourneeId(String tourneeId) {
        this.tourneeId = tourneeId;
    }

    public String getPressoirId() {
        return pressoirId;
    }

    public void setPressoirId(String pressoirId) {
        this.pressoirId = pressoirId;
    }

    public String getBenneRessourceId() {
        return benneRessourceId;
    }

    public void setBenneRessourceId(String benneRessourceId) {
        this.benneRessourceId = benneRessourceId;
    }

    public double getPoids() {
        return poids;
    }

    public void setPoids(double poids) {
        this.poids = poids;
    }

    public QualiteOlive getQualite() {
        return qualite;
    }

    public void setQualite(QualiteOlive qualite) {
        this.qualite = qualite;
    }

    public Instant getDateReception() {
        return dateReception;
    }

    public void setDateReception(Instant dateReception) {
        this.dateReception = dateReception;
    }

    public String getResponsablePressoirId() {
        return responsablePressoirId;
    }

    public void setResponsablePressoirId(String responsablePressoirId) {
        this.responsablePressoirId = responsablePressoirId;
    }
}
