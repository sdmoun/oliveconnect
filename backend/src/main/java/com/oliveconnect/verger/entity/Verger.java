package com.oliveconnect.verger.entity;

import com.oliveconnect.common.enums.StatutVerger;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Document(collection = "vergers")
@CompoundIndex(name = "agriculteur_statut_idx", def = "{'agriculteurId': 1, 'statut': 1}")
public class Verger {

    @Id
    private String id;

    private String nom;

    private String agriculteurId;

    /**
     * Index 2dsphere déclaré explicitement par DatabaseBootstrap (pas
     * @GeoSpatialIndexed) : son attribut bucketSize, hérité de l'ancien index
     * 2d/geoHaystack, n'a plus de sens pour un 2dsphere et MongoPersistentEntityIndexResolver
     * le journalise à chaque résolution — en déclarant l'index nous-mêmes, on
     * évite ce chemin de code.
     */
    private GeoJsonPoint localisation;

    private double superficie;

    @Indexed
    private StatutVerger statut = StatutVerger.EN_ATTENTE;

    private double niveauMaturite;

    /**
     * Motif calculé (pas une nouvelle source de vérité) : mis à jour par
     * VergerService.appliquerMesureMaturite en même temps que niveauMaturite,
     * pour éviter une requête sur donneesCapteurMaturite à chaque affichage
     * de la liste des vergers ou de la carte publique.
     */
    private Instant dateDerniereMesureMaturite;

    private List<Parcelle> parcelles = new ArrayList<>();

    @CreatedDate
    private Instant dateCreation;

    public Verger() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getAgriculteurId() {
        return agriculteurId;
    }

    public void setAgriculteurId(String agriculteurId) {
        this.agriculteurId = agriculteurId;
    }

    public GeoJsonPoint getLocalisation() {
        return localisation;
    }

    public void setLocalisation(GeoJsonPoint localisation) {
        this.localisation = localisation;
    }

    public double getSuperficie() {
        return superficie;
    }

    public void setSuperficie(double superficie) {
        this.superficie = superficie;
    }

    public StatutVerger getStatut() {
        return statut;
    }

    public void setStatut(StatutVerger statut) {
        this.statut = statut;
    }

    public double getNiveauMaturite() {
        return niveauMaturite;
    }

    public void setNiveauMaturite(double niveauMaturite) {
        this.niveauMaturite = niveauMaturite;
    }

    public Instant getDateDerniereMesureMaturite() {
        return dateDerniereMesureMaturite;
    }

    public void setDateDerniereMesureMaturite(Instant dateDerniereMesureMaturite) {
        this.dateDerniereMesureMaturite = dateDerniereMesureMaturite;
    }

    public List<Parcelle> getParcelles() {
        return parcelles;
    }

    public void setParcelles(List<Parcelle> parcelles) {
        this.parcelles = parcelles;
    }

    public Instant getDateCreation() {
        return dateCreation;
    }

    public void setDateCreation(Instant dateCreation) {
        this.dateCreation = dateCreation;
    }
}
