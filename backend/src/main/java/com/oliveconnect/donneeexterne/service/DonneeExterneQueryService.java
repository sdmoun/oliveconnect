package com.oliveconnect.donneeexterne.service;

import com.oliveconnect.donneeexterne.entity.DonneeCapteurMaturite;
import com.oliveconnect.donneeexterne.entity.DonneeMeteo;
import com.oliveconnect.donneeexterne.repository.DonneeCapteurMaturiteRepository;
import com.oliveconnect.donneeexterne.repository.DonneeMeteoRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Lecture des flux externes pour l'API (distinct de {@link DonneeExterneImportService},
 * qui est le job d'alimentation périodique) : deux responsabilités différentes.
 */
@Service
public class DonneeExterneQueryService {

    private final DonneeMeteoRepository meteoRepository;
    private final DonneeCapteurMaturiteRepository capteurRepository;

    public DonneeExterneQueryService(DonneeMeteoRepository meteoRepository,
                                      DonneeCapteurMaturiteRepository capteurRepository) {
        this.meteoRepository = meteoRepository;
        this.capteurRepository = capteurRepository;
    }

    public List<DonneeMeteo> meteoParVerger(String vergerId) {
        return meteoRepository.findByVergerIdOrderByDateDesc(vergerId);
    }

    /** Panneau « Détail du verger » : les N derniers relevés météo seulement. */
    public List<DonneeMeteo> meteoRecente(String vergerId, int limite) {
        return meteoRepository.findByVergerIdOrderByDateDesc(vergerId, PageRequest.of(0, limite));
    }

    public DonneeMeteo derniereMeteo(String vergerId) {
        return meteoRepository.findTopByVergerIdOrderByDateDesc(vergerId).orElse(null);
    }

    public List<DonneeCapteurMaturite> maturiteParVerger(String vergerId) {
        return capteurRepository.findByVergerIdOrderByDateDesc(vergerId);
    }

    /** Panneau « Détail du verger » : les N derniers relevés de maturité seulement. */
    public List<DonneeCapteurMaturite> maturiteRecente(String vergerId, int limite) {
        return capteurRepository.findByVergerIdOrderByDateDesc(vergerId, PageRequest.of(0, limite));
    }

    public DonneeCapteurMaturite derniereMaturite(String vergerId) {
        return capteurRepository.findTopByVergerIdOrderByDateDesc(vergerId).orElse(null);
    }

    /** Avertissement « Planifier tournée » : de la pluie a-t-elle été mesurée sur ce verger dans les dernières 24h ? */
    public boolean pluieDernieres24h(String vergerId) {
        Instant seuil = Instant.now().minus(Duration.ofHours(24));
        return meteoRepository.existsByVergerIdAndDateAfterAndPluviometrieMmGreaterThan(vergerId, seuil, 0.0);
    }
}
