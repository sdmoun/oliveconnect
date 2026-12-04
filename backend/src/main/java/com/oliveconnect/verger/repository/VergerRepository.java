package com.oliveconnect.verger.repository;

import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.verger.entity.Verger;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Point;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface VergerRepository extends MongoRepository<Verger, String> {

    /** Clé naturelle utilisée par l'import météo/capteurs (III.2) : le verger y est référencé par son nom. */
    Optional<Verger> findByNom(String nom);

    List<Verger> findByAgriculteurId(String agriculteurId);

    List<Verger> findByAgriculteurIdAndStatut(String agriculteurId, StatutVerger statut);

    List<Verger> findByStatut(StatutVerger statut);

    List<Verger> findByLocalisationNear(Point point, Distance distance);
}
