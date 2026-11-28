package com.oliveconnect.statistique.controller;

import com.oliveconnect.statistique.dto.StatistiqueAgregeeResponse;
import com.oliveconnect.statistique.service.StatistiqueAggregationService;
import com.oliveconnect.statistique.service.StatistiqueQueryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/statistiques")
@PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','RESPONSABLE_PRESSOIR','ADMINISTRATEUR')")
public class StatistiqueController {

    private final StatistiqueQueryService queryService;
    private final StatistiqueAggregationService aggregationService;

    public StatistiqueController(StatistiqueQueryService queryService,
                                  StatistiqueAggregationService aggregationService) {
        this.queryService = queryService;
        this.aggregationService = aggregationService;
    }

    @GetMapping
    public List<StatistiqueAgregeeResponse> tableauDeBord(@RequestParam(required = false) String periode) {
        return queryService.tableauDeBord(periode).stream().map(StatistiqueAgregeeResponse::from).toList();
    }

    @GetMapping("/verger/{vergerId}")
    public List<StatistiqueAgregeeResponse> historiqueVerger(@PathVariable String vergerId) {
        return queryService.historiqueVerger(vergerId).stream().map(StatistiqueAgregeeResponse::from).toList();
    }

    @PostMapping("/recalculer")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public void recalculerManuellement() {
        aggregationService.recalculer();
    }
}
