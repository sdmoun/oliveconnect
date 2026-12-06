package com.oliveconnect.pressoir.repository;

import com.oliveconnect.pressoir.entity.ReceptionPressoir;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface ReceptionPressoirRepository extends MongoRepository<ReceptionPressoir, String> {

    List<ReceptionPressoir> findByPressoirIdOrderByDateReceptionDesc(String pressoirId);

    List<ReceptionPressoir> findByTourneeId(String tourneeId);

    boolean existsByTourneeIdAndBenneRessourceId(String tourneeId, String benneRessourceId);
}
