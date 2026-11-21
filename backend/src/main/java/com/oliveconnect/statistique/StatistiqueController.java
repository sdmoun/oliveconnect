package com.oliveconnect.statistique;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

@RestController
@RequestMapping("/api/statistiques")
@PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','RESPONSABLE_PRESSOIR','ADMINISTRATEUR')")
public class StatistiqueController {

    private static final DateTimeFormatter PERIODE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM")
            .withZone(ZoneId.systemDefault());

    private final StatistiqueAgregeeRepository statistiqueRepository;
    private final StatistiqueAggregationService aggregationService;

    public StatistiqueController(StatistiqueAgregeeRepository statistiqueRepository,
                                  StatistiqueAggregationService aggregationService) {
        this.statistiqueRepository = statistiqueRepository;
        this.aggregationService = aggregationService;
    }

    @GetMapping
    public List<StatistiqueAgregee> tableauDeBord(@RequestParam(required = false) String periode) {
        String p = periode != null ? periode : PERIODE_FORMAT.format(Instant.now());
        return statistiqueRepository.findByPeriode(p);
    }

    @GetMapping("/verger/{vergerId}")
    public List<StatistiqueAgregee> historiqueVerger(@PathVariable String vergerId) {
        return statistiqueRepository.findByVergerIdOrderByPeriodeDesc(vergerId);
    }

    @PostMapping("/recalculer")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public void recalculerManuellement() {
        aggregationService.recalculer();
    }
}
