package com.oliveconnect.tournee.repository;

import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.tournee.entity.Tournee;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.Update;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface TourneeRepository extends MongoRepository<Tournee, String> {

    List<Tournee> findByStatut(StatutTournee statut);

    /**
     * Tournées qui occupent des ressources un jour donné : égalité ($in) sur statut,
     * puis plage [debut, fin[ sur dateTournee — préfixe exact de l'index
     * {statut: 1, dateTournee: 1} dans l'ordre de la règle ESR (Equality puis Range).
     * $gte/$lt explicites : une tournée à minuit pile appartient bien à ce jour
     * (le « Between » dérivé de Spring Data exclut les bornes).
     */
    @Query("{ 'statut': { '$in': ?0 }, 'dateTournee': { '$gte': ?1, '$lt': ?2 } }")
    List<Tournee> findOccupantesDuJour(Collection<StatutTournee> statuts, Instant debut, Instant fin);

    /**
     * Retire une récolte annulée d'une tournée encore PLANIFIEE : un seul
     * updateOne($pull) atomique, ciblé par _id, sans relire ni réécrire la tournée.
     * Idempotent : rejoué, il ne modifie plus rien.
     */
    @Query("{ '_id': ?0, 'statut': 'PLANIFIEE' }")
    @Update("{ '$pull': { 'recolteIds': ?1 } }")
    long retirerRecolte(String tourneeId, String recolteId);

    /**
     * $in sur statut : utilisé par /api/tournees/recevables (EN_COURS ou TERMINEE) — reste
     * un préfixe exact de l'index {statut:1, dateTournee:1} (règle ESR : l'égalité, même
     * exprimée en $in sur un ensemble de valeurs, reste la partie "Equality" de l'index).
     */
    List<Tournee> findByStatutIn(Collection<StatutTournee> statuts);

    /** Égalité sur statut puis plage sur dateTournee : préfixe exact de l'index {statut:1, dateTournee:1} (règle ESR). */
    List<Tournee> findByStatutAndDateTourneeBetween(StatutTournee statut, Instant debut, Instant fin);

    /**
     * Plage seule, sans égalité sur statut : ne consomme pas l'index {statut:1,
     * dateTournee:1} en tête — acceptable ici (filtre par date sans statut
     * reste un cas secondaire par rapport au filtre par statut, principal
     * usage de GET /api/tournees).
     */
    List<Tournee> findByDateTourneeBetween(Instant debut, Instant fin);

    List<Tournee> findByChefEquipeId(String chefEquipeId);

    List<Tournee> findByRessourcesAffecteesRessourceIdOrderByDateTourneeAsc(String ressourceId);

    /**
     * Tournées d'une ressource à partir d'un jour : égalité sur ressourceId puis intervalle
     * sur dateTournee, servi par l'index ressource_date_idx dans l'ordre ESR.
     */
    List<Tournee> findByRessourcesAffecteesRessourceIdAndDateTourneeGreaterThanEqualOrderByDateTourneeAsc(
            String ressourceId, Instant depuis);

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
