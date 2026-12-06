package com.oliveconnect.statistique.controller;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.statistique.dto.StatistiqueAgregeeResponse;
import com.oliveconnect.statistique.dto.TableauDeBordResponse;
import com.oliveconnect.statistique.service.StatistiqueAggregationService;
import com.oliveconnect.statistique.service.StatistiqueQueryService;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.service.UtilisateurService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/statistiques")
@PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','RESPONSABLE_PRESSOIR','ADMINISTRATEUR')")
public class StatistiqueController {

    private final StatistiqueQueryService queryService;
    private final StatistiqueAggregationService aggregationService;
    private final UtilisateurService utilisateurService;

    public StatistiqueController(StatistiqueQueryService queryService, StatistiqueAggregationService aggregationService,
                                 UtilisateurService utilisateurService) {
        this.queryService = queryService;
        this.aggregationService = aggregationService;
        this.utilisateurService = utilisateurService;
    }

    /** Le responsable du pressoir ne voit que son pressoir ; les autres rôles, toute l'exploitation. */
    @GetMapping
    public TableauDeBordResponse tableauDeBord(Authentication authentication,
                                               @RequestParam(required = false) String periode) {
        Utilisateur utilisateur = utilisateurService.findByEmail(authentication.getName());
        String pressoirId = null;
        if (utilisateur.getRole() == RoleUtilisateur.RESPONSABLE_PRESSOIR) {
            pressoirId = utilisateur.getProfil() != null ? utilisateur.getProfil().getPressoirId() : null;
            if (pressoirId == null || pressoirId.isBlank()) {
                throw new BusinessRuleException("Aucun pressoir n'est affecté à ce responsable");
            }
        }
        return queryService.tableauDeBord(periode, pressoirId);
    }

    @GetMapping("/verger/{vergerId}")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE','ADMINISTRATEUR')")
    public List<StatistiqueAgregeeResponse> historiqueVerger(@PathVariable String vergerId) {
        return queryService.historiqueVerger(vergerId).stream().map(StatistiqueAgregeeResponse::from).toList();
    }

    /** Recalcul immédiat d'un mois (le mois courant par défaut), sans attendre le job. */
    @PostMapping("/recalculer")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public void recalculerManuellement(@RequestParam(required = false) String periode) {
        aggregationService.recalculerPeriode(
                periode != null && !periode.isBlank() ? periode : StatistiqueAggregationService.periodeCourante());
    }
}
