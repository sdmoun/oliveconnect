package com.oliveconnect.verger;

import com.oliveconnect.common.enums.StatutVerger;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Point;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface VergerRepository extends MongoRepository<Verger, String> {

    List<Verger> findByAgriculteurId(String agriculteurId);

    List<Verger> findByStatut(StatutVerger statut);

    List<Verger> findByLocalisationNear(Point point, Distance distance);
}
