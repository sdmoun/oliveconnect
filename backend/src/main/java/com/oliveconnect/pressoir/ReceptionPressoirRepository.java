package com.oliveconnect.pressoir;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface ReceptionPressoirRepository extends MongoRepository<ReceptionPressoir, String> {

    List<ReceptionPressoir> findByPressoirIdOrderByDateReceptionDesc(String pressoirId);

    List<ReceptionPressoir> findByTourneeId(String tourneeId);
}
