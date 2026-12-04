package com.oliveconnect.donneeexterne.service;

import com.oliveconnect.donneeexterne.entity.DonneeCapteurMaturite;
import com.oliveconnect.donneeexterne.entity.DonneeMeteo;
import com.oliveconnect.donneeexterne.repository.DonneeCapteurMaturiteRepository;
import com.oliveconnect.donneeexterne.repository.DonneeMeteoRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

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

    /**
     * Avertissement « Planifier tournée » : parmi les vergers donnés, lesquels ont eu
     * de la pluie dans les dernières 24h — une seule requête pour toute la liste de
     * récoltes à enrichir, pas une requête par récolte/verger.
     */
    public Set<String> vergersAvecPluieDernieres24h(Collection<String> vergerIds) {
        if (vergerIds.isEmpty()) {
            return Set.of();
        }
        Instant seuil = Instant.now().minus(Duration.ofHours(24));
        return meteoRepository.findByVergerIdInAndDateAfterAndPluviometrieMmGreaterThan(vergerIds, seuil, 0.0)
                .stream().map(DonneeMeteo::getVergerId).collect(Collectors.toSet());
    }
}
