package com.oliveconnect.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.config.EnableMongoAuditing;

/**
 * Active le remplissage automatique des champs @CreatedDate / @LastModifiedDate
 * (dateCreation, dateModification, dateSignalement, dateEnvoi, ...).
 *
 * MongoTransactionManager permet @Transactional sur les Services qui écrivent dans
 * plusieurs collections (ex. TourneeService.planifier) : exige un MongoDB en replica
 * set (même à un seul nœud) — un mongod standalone refuse les transactions.
 */
@Configuration
@EnableMongoAuditing
public class MongoConfig {

    @Bean
    public MongoTransactionManager transactionManager(MongoDatabaseFactory dbFactory) {
        return new MongoTransactionManager(dbFactory);
    }
}
