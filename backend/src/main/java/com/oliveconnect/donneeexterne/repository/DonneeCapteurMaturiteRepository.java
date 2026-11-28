package com.oliveconnect.donneeexterne.repository;

import com.oliveconnect.donneeexterne.entity.DonneeCapteurMaturite;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface DonneeCapteurMaturiteRepository extends MongoRepository<DonneeCapteurMaturite, String> {

    List<DonneeCapteurMaturite> findByVergerIdOrderByDateDesc(String vergerId);

    Optional<DonneeCapteurMaturite> findTopByVergerIdOrderByDateDesc(String vergerId);
}
