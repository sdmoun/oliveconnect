package com.oliveconnect.recolte;

import com.oliveconnect.common.enums.StatutRecolte;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface RecolteRepository extends MongoRepository<Recolte, String> {

    List<Recolte> findByAgriculteurId(String agriculteurId);

    List<Recolte> findByAgriculteurIdAndStatut(String agriculteurId, StatutRecolte statut);

    List<Recolte> findByStatutOrderByDateSouhaiteeAsc(StatutRecolte statut);

    List<Recolte> findByTourneeId(String tourneeId);

    List<Recolte> findByVergerId(String vergerId);
}
