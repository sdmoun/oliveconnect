package com.oliveconnect.tournee;

import com.oliveconnect.common.enums.StatutTournee;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface TourneeRepository extends MongoRepository<Tournee, String> {

    List<Tournee> findByStatut(StatutTournee statut);

    List<Tournee> findByChefEquipeId(String chefEquipeId);

    List<Tournee> findByDateTourneeBetween(java.time.Instant debut, java.time.Instant fin);
}
