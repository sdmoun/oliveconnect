package com.oliveconnect.pressoir.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Poids d'olives déjà reçu par un pressoir pour un jour donné (fuseau Africa/Tunis).
 *
 * Motif « Computed » (cours, motifs de conception) : la somme des réceptions du jour
 * est pré-calculée et tenue à jour à chaque réception ($inc), au lieu d'être recalculée
 * à chaque lecture. Surtout, un compteur dans UN document permet de vérifier et
 * d'incrémenter en une seule opération atomique (updateOne avec condition sur
 * poidsRecu) : deux réceptions simultanées ne peuvent pas dépasser la capacité du jour.
 *
 * Un document par (pressoir, jour) — index unique {pressoirId: 1, jour: 1}, qui sert
 * aussi l'upsert et la lecture groupée de l'écran (égalité sur les deux champs).
 * Le compteur repart naturellement de zéro chaque jour (nouveau document).
 * jour est stocké au format ISO "aaaa-mm-jj" : comparable, lisible, sans ambiguïté de fuseau.
 */
@Document(collection = "chargesPressoir")
@CompoundIndex(name = "pressoir_jour_unique", def = "{'pressoirId': 1, 'jour': 1}", unique = true)
public class ChargePressoir {

    @Id
    private String id;

    private String pressoirId;
    private String jour;
    private double poidsRecu;

    public ChargePressoir() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getPressoirId() {
        return pressoirId;
    }

    public void setPressoirId(String pressoirId) {
        this.pressoirId = pressoirId;
    }

    public String getJour() {
        return jour;
    }

    public void setJour(String jour) {
        this.jour = jour;
    }

    public double getPoidsRecu() {
        return poidsRecu;
    }

    public void setPoidsRecu(double poidsRecu) {
        this.poidsRecu = poidsRecu;
    }
}
