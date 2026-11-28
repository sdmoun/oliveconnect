package com.oliveconnect.pressoir.repository;

import com.oliveconnect.pressoir.entity.Pressoir;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PressoirRepository extends MongoRepository<Pressoir, String> {
}
