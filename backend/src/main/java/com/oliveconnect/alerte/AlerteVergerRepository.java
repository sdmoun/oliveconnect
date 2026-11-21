package com.oliveconnect.alerte;

import com.oliveconnect.common.enums.StatutAlerte;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface AlerteVergerRepository extends MongoRepository<AlerteVerger, String> {

    List<AlerteVerger> findByStatutOrderByDateSignalementDesc(StatutAlerte statut);

    List<AlerteVerger> findByVergerId(String vergerId);

    List<AlerteVerger> findByAgriculteurId(String agriculteurId);

    List<AlerteVerger> findAllByOrderByDateSignalementDesc();
}
