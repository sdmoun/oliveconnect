package com.oliveconnect.verger.repository;

import com.oliveconnect.verger.entity.Parcelle;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface ParcelleRepository extends MongoRepository<Parcelle, String> {

    /** « Les parcelles de ce verger » : servie par l'index {vergerId: 1}. */
    List<Parcelle> findByVergerIdOrderByNomAsc(String vergerId);
}
