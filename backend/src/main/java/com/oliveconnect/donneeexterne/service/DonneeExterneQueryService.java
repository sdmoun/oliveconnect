package com.oliveconnect.donneeexterne.service;

import com.oliveconnect.donneeexterne.entity.DonneeCapteurMaturite;
import com.oliveconnect.donneeexterne.entity.DonneeMeteo;
import com.oliveconnect.donneeexterne.repository.DonneeCapteurMaturiteRepository;
import com.oliveconnect.donneeexterne.repository.DonneeMeteoRepository;
import org.springframework.stereotype.Service;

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

    public DonneeMeteo derniereMeteo(String vergerId) {
        return meteoRepository.findTopByVergerIdOrderByDateDesc(vergerId).orElse(null);
    }

    public List<DonneeCapteurMaturite> maturiteParVerger(String vergerId) {
        return capteurRepository.findByVergerIdOrderByDateDesc(vergerId);
    }

    public DonneeCapteurMaturite derniereMaturite(String vergerId) {
        return capteurRepository.findTopByVergerIdOrderByDateDesc(vergerId).orElse(null);
    }
}
