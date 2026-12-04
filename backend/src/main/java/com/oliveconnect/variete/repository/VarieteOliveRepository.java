package com.oliveconnect.variete.repository;

import com.oliveconnect.variete.entity.VarieteOlive;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface VarieteOliveRepository extends MongoRepository<VarieteOlive, String> {

    /** Clé naturelle du référentiel variétés (import idempotent). */
    Optional<VarieteOlive> findByNom(String nom);
}
