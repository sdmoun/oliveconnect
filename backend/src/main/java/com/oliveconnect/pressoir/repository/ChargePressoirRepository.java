package com.oliveconnect.pressoir.repository;

import com.oliveconnect.pressoir.entity.ChargePressoir;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ChargePressoirRepository extends MongoRepository<ChargePressoir, String> {

    Optional<ChargePressoir> findByPressoirIdAndJour(String pressoirId, String jour);

    /** Écran des pressoirs : charges du jour de tous les pressoirs affichés, en une seule requête ($in). */
    List<ChargePressoir> findByJourAndPressoirIdIn(String jour, Collection<String> pressoirIds);
}
