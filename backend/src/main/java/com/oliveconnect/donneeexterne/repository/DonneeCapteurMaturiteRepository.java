package com.oliveconnect.donneeexterne.repository;

import com.oliveconnect.donneeexterne.entity.DonneeCapteurMaturite;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface DonneeCapteurMaturiteRepository extends MongoRepository<DonneeCapteurMaturite, String> {

    List<DonneeCapteurMaturite> findByVergerIdOrderByDateDesc(String vergerId);

    Optional<DonneeCapteurMaturite> findTopByVergerIdOrderByDateDesc(String vergerId);

    /**
     * Pas d'index unique possible sur une collection time series (MongoDB ne
     * l'autorise pas) : l'import vérifie donc l'existence avant d'insérer.
     * Servie par l'index automatique {metaField, timeField} de la collection
     * (égalité sur les deux, cf. règle ESR) — pas de scan.
     */
    boolean existsByVergerIdAndDate(String vergerId, Instant date);
}
