package com.oliveconnect.donneeexterne.repository;

import com.oliveconnect.donneeexterne.entity.DonneeMeteo;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DonneeMeteoRepository extends MongoRepository<DonneeMeteo, String> {

    List<DonneeMeteo> findByVergerIdOrderByDateDesc(String vergerId);

    /** Pour le panneau « Détail du verger » : les N derniers relevés seulement. */
    List<DonneeMeteo> findByVergerIdOrderByDateDesc(String vergerId, Pageable pageable);

    Optional<DonneeMeteo> findTopByVergerIdOrderByDateDesc(String vergerId);

    /**
     * Pas d'index unique possible sur une collection time series (MongoDB ne
     * l'autorise pas) : l'import vérifie donc l'existence avant d'insérer.
     * Servie par l'index automatique {metaField, timeField} de la collection
     * (égalité sur les deux, cf. règle ESR) — pas de scan.
     */
    boolean existsByVergerIdAndDate(String vergerId, Instant date);

    /**
     * Avertissement « Planifier tournée » : une seule requête pour toute la liste de
     * récoltes à enrichir (vergerId IN ...), au lieu d'une requête par verger —
     * l'index automatique {metaField, timeField} sert l'égalité/IN sur vergerId en préfixe.
     */
    List<DonneeMeteo> findByVergerIdInAndDateAfterAndPluviometrieMmGreaterThan(
            Collection<String> vergerIds, Instant seuil, double pluviometrieMm);
}
