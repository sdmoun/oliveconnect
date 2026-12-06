package com.oliveconnect.alerte.repository;

import com.oliveconnect.alerte.entity.AlerteVerger;
import com.oliveconnect.common.enums.StatutAlerte;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;

public interface AlerteVergerRepository extends MongoRepository<AlerteVerger, String> {

    List<AlerteVerger> findByStatutOrderByDateSignalementDesc(StatutAlerte statut);

    /** Complément de la requête ci-dessus pour la file (voir AlerteVergerService.findAllPourFile). */
    List<AlerteVerger> findByStatutNotOrderByDateSignalementDesc(StatutAlerte statut);

    List<AlerteVerger> findByAgriculteurId(String agriculteurId);

    /** Alertes encore ouvertes (NOUVELLE, EN_COURS_TRAITEMENT) : celles pour lesquelles on propose une solution. */
    List<AlerteVerger> findByStatutInOrderByDateSignalementDesc(Collection<StatutAlerte> statuts);

    List<AlerteVerger> findAllByOrderByDateSignalementDesc();
}
