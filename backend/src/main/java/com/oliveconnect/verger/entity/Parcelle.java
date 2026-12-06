package com.oliveconnect.verger.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Collection racine référencée par son verger (règle R3), et non plus
 * sous-document embarqué : un verger peut compter des centaines de parcelles
 * — relation « un-à-plusieurs » du cours (diapo 9 : « Référencer : l'id du
 * parent dans chaque enfant »), qu'un tableau embarqué ferait grossir sans
 * borne (anti-patron du tableau non borné, diapo 13).
 *
 * <p>La référence est portée par l'enfant ({@code vergerId}), jamais par un
 * tableau {@code parcelleIds} côté verger, qui reproduirait le même tableau
 * non borné. Index {@code {vergerId: 1}} : sert la seule requête fréquente,
 * « les parcelles d'un verger » (liste, comptage et variétés groupés).</p>
 */
@Document(collection = "parcelles")
public class Parcelle {

    @Id
    private String id;

    @Indexed
    private String vergerId;

    private String nom;
    private double superficie;
    private int nombreArbres;
    private double niveauMaturite;
    private VarieteSnapshot variete;

    public Parcelle() {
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

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public double getSuperficie() {
        return superficie;
    }

    public void setSuperficie(double superficie) {
        this.superficie = superficie;
    }

    public int getNombreArbres() {
        return nombreArbres;
    }

    public void setNombreArbres(int nombreArbres) {
        this.nombreArbres = nombreArbres;
    }

    public double getNiveauMaturite() {
        return niveauMaturite;
    }

    public void setNiveauMaturite(double niveauMaturite) {
        this.niveauMaturite = niveauMaturite;
    }

    public VarieteSnapshot getVariete() {
        return variete;
    }

    public void setVariete(VarieteSnapshot variete) {
        this.variete = variete;
    }
}
