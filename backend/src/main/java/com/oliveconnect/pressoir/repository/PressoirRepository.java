package com.oliveconnect.pressoir.repository;

import com.oliveconnect.pressoir.entity.Pressoir;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface PressoirRepository extends MongoRepository<Pressoir, String> {

    /** Clé naturelle du référentiel pressoirs (import idempotent). */
    Optional<Pressoir> findByNom(String nom);
}
