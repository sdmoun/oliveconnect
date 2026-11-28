package com.oliveconnect.ressource.entity;

import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.TypeRessource;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Document(collection = "ressources")
@CompoundIndexes({
        @CompoundIndex(name = "type_statut_idx", def = "{'type': 1, 'statut': 1}")
})
public class Ressource {

    @Id
    private String id;

    private TypeRessource type;
    private String libelle;
    private StatutRessource statut = StatutRessource.DISPONIBLE;
    private String responsableLogistiqueId;
    private Map<String, Object> attributsSpecifiques = new HashMap<>();
    private List<CreneauDisponibilite> disponibilites = new ArrayList<>();

    public Ressource() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public TypeRessource getType() {
        return type;
    }

    public void setType(TypeRessource type) {
        this.type = type;
    }

    public String getLibelle() {
        return libelle;
    }

    public void setLibelle(String libelle) {
        this.libelle = libelle;
    }

    public StatutRessource getStatut() {
        return statut;
    }

    public void setStatut(StatutRessource statut) {
        this.statut = statut;
    }

    public String getResponsableLogistiqueId() {
        return responsableLogistiqueId;
    }

    public void setResponsableLogistiqueId(String responsableLogistiqueId) {
        this.responsableLogistiqueId = responsableLogistiqueId;
    }

    public Map<String, Object> getAttributsSpecifiques() {
        return attributsSpecifiques;
    }

    public void setAttributsSpecifiques(Map<String, Object> attributsSpecifiques) {
        this.attributsSpecifiques = attributsSpecifiques;
    }

    public List<CreneauDisponibilite> getDisponibilites() {
        return disponibilites;
    }

    public void setDisponibilites(List<CreneauDisponibilite> disponibilites) {
        this.disponibilites = disponibilites;
    }
}
