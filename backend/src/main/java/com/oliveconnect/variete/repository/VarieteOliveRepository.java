package com.oliveconnect.variete.repository;

import com.oliveconnect.variete.entity.VarieteOlive;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface VarieteOliveRepository extends MongoRepository<VarieteOlive, String> {
}
