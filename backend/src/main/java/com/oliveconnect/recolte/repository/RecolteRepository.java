package com.oliveconnect.recolte.repository;

import com.oliveconnect.common.enums.StatutRecolte;
import com.oliveconnect.recolte.entity.Recolte;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;

public interface RecolteRepository extends MongoRepository<Recolte, String> {

    List<Recolte> findByAgriculteurId(String agriculteurId);

    List<Recolte> findByStatutOrderByDateSouhaiteeAsc(StatutRecolte statut);

    List<Recolte> findByVergerIdAndStatutIn(String vergerId, Collection<StatutRecolte> statuts);

    /**
     * Récoltes actives de plusieurs vergers en une requête : égalité ($in) sur statut,
     * préfixe de l'index {statut: 1, dateSouhaitee: 1} ; vergerId filtre ensuite les
     * entrées de cet index (peu nombreuses : seules les récoltes en cours).
     */
    List<Recolte> findByStatutInAndVergerIdIn(Collection<StatutRecolte> statuts, Collection<String> vergerIds);
}
