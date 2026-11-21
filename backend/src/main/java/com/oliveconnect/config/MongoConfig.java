package com.oliveconnect.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableMongoAuditing;

/**
 * Active le remplissage automatique des champs @CreatedDate / @LastModifiedDate
 * (dateCreation, dateModification, dateSignalement, dateEnvoi, ...).
 */
@Configuration
@EnableMongoAuditing
public class MongoConfig {
}
