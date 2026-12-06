package com.oliveconnect.utilisateur.entity;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutCompte;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;

@Document(collection = "utilisateurs")
public class Utilisateur {

    @Id
    private String id;

    private String nom;
    private String prenom;

    @Indexed(unique = true)
    private String email;

    @Field("motDePasseHash")
    private String motDePasseHash;

    private String telephone;

    @Indexed
    private RoleUtilisateur role;

    private boolean actif = true;

    /**
     * Par défaut VALIDE : un document existant créé avant l'introduction de ce
     * champ (donc sans cette clé en base) se désérialise avec cette valeur,
     * sans migration explicite nécessaire — seule l'auto-inscription
     * (UtilisateurService.create) positionne explicitement EN_ATTENTE.
     */
    private StatutCompte statutCompte = StatutCompte.VALIDE;

    private ProfilUtilisateur profil;

    /**
     * Aide en ligne (sujet §III.1) : false tant que l'utilisateur n'a ni suivi
     * ni refusé la visite guidée, qui lui est alors proposée à la connexion.
     * Stocké sur le compte (et non dans le navigateur) pour ne la proposer
     * qu'une fois, quel que soit l'appareil. Un ancien document sans cette clé
     * se lit false : la visite est proposée une fois aux comptes existants.
     */
    private boolean visiteGuideeVue;

    @CreatedDate
    private Instant dateCreation;

    public Utilisateur() {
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

    public String getPrenom() {
        return prenom;
    }

    public void setPrenom(String prenom) {
        this.prenom = prenom;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getMotDePasseHash() {
        return motDePasseHash;
    }

    public void setMotDePasseHash(String motDePasseHash) {
        this.motDePasseHash = motDePasseHash;
    }

    public String getTelephone() {
        return telephone;
    }

    public void setTelephone(String telephone) {
        this.telephone = telephone;
    }

    public RoleUtilisateur getRole() {
        return role;
    }

    public void setRole(RoleUtilisateur role) {
        this.role = role;
    }

    public boolean isActif() {
        return actif;
    }

    public void setActif(boolean actif) {
        this.actif = actif;
    }

    public StatutCompte getStatutCompte() {
        return statutCompte;
    }

    public void setStatutCompte(StatutCompte statutCompte) {
        this.statutCompte = statutCompte;
    }

    public ProfilUtilisateur getProfil() {
        return profil;
    }

    public void setProfil(ProfilUtilisateur profil) {
        this.profil = profil;
    }

    public boolean isVisiteGuideeVue() {
        return visiteGuideeVue;
    }

    public void setVisiteGuideeVue(boolean visiteGuideeVue) {
        this.visiteGuideeVue = visiteGuideeVue;
    }

    public Instant getDateCreation() {
        return dateCreation;
    }

    public void setDateCreation(Instant dateCreation) {
        this.dateCreation = dateCreation;
    }
}
