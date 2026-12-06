package com.oliveconnect.pressoir.repository;

import com.oliveconnect.pressoir.entity.ChargePressoir;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ChargePressoirRepository extends MongoRepository<ChargePressoir, String> {

    Optional<ChargePressoir> findByPressoirIdAndJour(String pressoirId, String jour);

    /** Écran des pressoirs : charges du jour de tous les pressoirs affichés, en une seule requête ($in). */
    List<ChargePressoir> findByJourAndPressoirIdIn(String jour, Collection<String> pressoirIds);

    /**
     * Planning d'un pressoir : égalité sur pressoirId puis intervalle de jours bornes
     * INCLUSES (index {pressoirId, jour}, ordre ESR). Requête écrite : « Between » de
     * Spring Data exclut les bornes ($gt/$lt), un planning d'un seul jour serait vide.
     */
    @Query(value = "{ 'pressoirId': ?0, 'jour': { $gte: ?1, $lte: ?2 } }", sort = "{ 'jour': 1 }")
    List<ChargePressoir> findPlanning(String pressoirId, String du, String au);
}
