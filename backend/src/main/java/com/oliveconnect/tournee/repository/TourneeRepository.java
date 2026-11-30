package com.oliveconnect.tournee.repository;

import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.tournee.entity.Tournee;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;

public interface TourneeRepository extends MongoRepository<Tournee, String> {

    List<Tournee> findByStatut(StatutTournee statut);

    List<Tournee> findByChefEquipeId(String chefEquipeId);

    List<Tournee> findByRessourcesAffecteesRessourceIdOrderByDateTourneeAsc(String ressourceId);

    /**
     * Égalité sur ressourcesAffectees.ressourceId puis plage sur dateTournee :
     * servie par l'index multikey existant {ressourcesAffectees.ressourceId:1,
     * dateTournee:1} (même préfixe que le calendrier d'une ressource). Le
     * filtre sur le statut (PLANIFIEE/EN_COURS) s'applique ensuite en mémoire,
     * sur le petit résultat déjà borné par ressource + jour — pas besoin d'un
     * index supplémentaire pour ça.
     */
    List<Tournee> findByRessourcesAffecteesRessourceIdAndDateTourneeBetween(
            String ressourceId, Instant debut, Instant fin);
}
