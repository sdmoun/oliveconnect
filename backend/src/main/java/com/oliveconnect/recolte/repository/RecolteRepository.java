package com.oliveconnect.recolte.repository;

import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.recolte.entity.Recolte;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;

public interface RecolteRepository extends MongoRepository<Recolte, String> {

    List<Recolte> findByAgriculteurId(String agriculteurId);

    List<Recolte> findByStatutOrderByDateSouhaiteeAsc(StatutRecolte statut);

    List<Recolte> findByVergerIdAndStatutIn(String vergerId, Collection<StatutRecolte> statuts);
}
