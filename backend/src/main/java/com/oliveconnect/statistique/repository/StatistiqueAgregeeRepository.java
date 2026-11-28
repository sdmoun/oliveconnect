package com.oliveconnect.statistique.repository;

import com.oliveconnect.statistique.entity.StatistiqueAgregee;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface StatistiqueAgregeeRepository extends MongoRepository<StatistiqueAgregee, String> {

    List<StatistiqueAgregee> findByPeriode(String periode);

    List<StatistiqueAgregee> findByVergerIdOrderByPeriodeDesc(String vergerId);

    Optional<StatistiqueAgregee> findByVergerIdAndPeriode(String vergerId, String periode);
}
