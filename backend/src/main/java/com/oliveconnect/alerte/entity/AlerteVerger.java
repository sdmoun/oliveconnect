package com.oliveconnect.alerte.entity;

import com.oliveconnect.common.enums.StatutAlerte;
import com.oliveconnect.common.enums.TypeAlerte;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexed;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexType;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "alertes")
@CompoundIndexes({
        @CompoundIndex(name = "statut_date_idx", def = "{'statut': 1, 'dateSignalement': -1}")
})
public class AlerteVerger {

    @Id
    private String id;

    @Indexed
    private String vergerId;

    private VergerSnapshot vergerSnapshot;

    @Indexed
    private String agriculteurId;

    private TypeAlerte type;
    private String description;

    @GeoSpatialIndexed(type = GeoSpatialIndexType.GEO_2DSPHERE)
    private GeoJsonPoint geolocalisation;

    private StatutAlerte statut = StatutAlerte.NOUVELLE;

    @CreatedDate
    private Instant dateSignalement;

    private String traitePar;
    private Instant dateTraitement;

    public AlerteVerger() {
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

    public VergerSnapshot getVergerSnapshot() {
        return vergerSnapshot;
    }

    public void setVergerSnapshot(VergerSnapshot vergerSnapshot) {
        this.vergerSnapshot = vergerSnapshot;
    }

    public String getAgriculteurId() {
        return agriculteurId;
    }

    public void setAgriculteurId(String agriculteurId) {
        this.agriculteurId = agriculteurId;
    }

    public TypeAlerte getType() {
        return type;
    }

    public void setType(TypeAlerte type) {
        this.type = type;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public GeoJsonPoint getGeolocalisation() {
        return geolocalisation;
    }

    public void setGeolocalisation(GeoJsonPoint geolocalisation) {
        this.geolocalisation = geolocalisation;
    }

    public StatutAlerte getStatut() {
        return statut;
    }

    public void setStatut(StatutAlerte statut) {
        this.statut = statut;
    }

    public Instant getDateSignalement() {
        return dateSignalement;
    }

    public void setDateSignalement(Instant dateSignalement) {
        this.dateSignalement = dateSignalement;
    }

    public String getTraitePar() {
        return traitePar;
    }

    public void setTraitePar(String traitePar) {
        this.traitePar = traitePar;
    }

    public Instant getDateTraitement() {
        return dateTraitement;
    }

    public void setDateTraitement(Instant dateTraitement) {
        this.dateTraitement = dateTraitement;
    }
}
