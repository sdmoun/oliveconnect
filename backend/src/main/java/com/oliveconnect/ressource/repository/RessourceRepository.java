package com.oliveconnect.ressource.repository;

import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.ressource.entity.Ressource;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface RessourceRepository extends MongoRepository<Ressource, String> {

    List<Ressource> findByType(TypeRessource type);

    List<Ressource> findByStatut(StatutRessource statut);

    List<Ressource> findByTypeAndStatut(TypeRessource type, StatutRessource statut);
}
