package com.oliveconnect.donneeexterne;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface DonneeMeteoRepository extends MongoRepository<DonneeMeteo, String> {

    List<DonneeMeteo> findByVergerIdOrderByDateDesc(String vergerId);

    Optional<DonneeMeteo> findTopByVergerIdOrderByDateDesc(String vergerId);
}
