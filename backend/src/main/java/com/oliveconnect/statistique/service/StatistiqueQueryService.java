package com.oliveconnect.statistique.service;

import com.oliveconnect.statistique.entity.StatistiqueAgregee;
import com.oliveconnect.statistique.repository.StatistiqueAgregeeRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Lecture du tableau de bord pour l'API (distinct de {@link StatistiqueAggregationService},
 * qui est le job de recalcul périodique) : deux responsabilités différentes.
 */
@Service
public class StatistiqueQueryService {

    private static final DateTimeFormatter PERIODE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM")
            .withZone(ZoneId.systemDefault());

    private final StatistiqueAgregeeRepository statistiqueRepository;

    public StatistiqueQueryService(StatistiqueAgregeeRepository statistiqueRepository) {
        this.statistiqueRepository = statistiqueRepository;
    }

    public List<StatistiqueAgregee> tableauDeBord(String periode) {
        String p = periode != null ? periode : PERIODE_FORMAT.format(Instant.now());
        return statistiqueRepository.findByPeriode(p);
    }

    public List<StatistiqueAgregee> historiqueVerger(String vergerId) {
        return statistiqueRepository.findByVergerIdOrderByPeriodeDesc(vergerId);
    }
}
