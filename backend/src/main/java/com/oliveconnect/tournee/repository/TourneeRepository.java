package com.oliveconnect.tournee.repository;

import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.tournee.entity.Tournee;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface TourneeRepository extends MongoRepository<Tournee, String> {

    List<Tournee> findByStatut(StatutTournee statut);

    List<Tournee> findByChefEquipeId(String chefEquipeId);

    List<Tournee> findByRessourcesAffecteesRessourceIdOrderByDateTourneeAsc(String ressourceId);
}
