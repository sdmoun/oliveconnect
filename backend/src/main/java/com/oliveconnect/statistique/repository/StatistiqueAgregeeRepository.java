package com.oliveconnect.statistique.repository;

import com.oliveconnect.statistique.entity.StatistiqueAgregee;
import com.oliveconnect.statistique.entity.TypeStatistique;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;
import java.util.Optional;

public interface StatistiqueAgregeeRepository extends MongoRepository<StatistiqueAgregee, String> {

    /** Écran du mois : tous les documents de la période, tous types confondus (index {periode: 1}). */
    List<StatistiqueAgregee> findByPeriode(String periode);

    Optional<StatistiqueAgregee> findByTypeAndCibleIdAndPeriode(TypeStatistique type, String cibleId, String periode);

    /**
     * Tendance d'une cible : égalité sur type et cibleId, intervalle sur periode bornes
     * incluses, tri sur periode — servie par l'index {type, cibleId, periode} (ESR).
     */
    @Query(value = "{ 'type': ?0, 'cibleId': ?1, 'periode': { $gte: ?2, $lte: ?3 } }", sort = "{ 'periode': 1 }")
    List<StatistiqueAgregee> findTendance(TypeStatistique type, String cibleId, String du, String au);

    /** Historique complet d'un verger, du plus récent au plus ancien. */
    List<StatistiqueAgregee> findByTypeAndCibleIdOrderByPeriodeDesc(TypeStatistique type, String cibleId);
}
