package com.oliveconnect.statistique.service;

import com.oliveconnect.common.exception.RequeteInvalideException;
import com.oliveconnect.pressoir.entity.Pressoir;
import com.oliveconnect.pressoir.service.PressoirService;
import com.oliveconnect.statistique.dto.TableauDeBordResponse;
import com.oliveconnect.statistique.dto.TableauDeBordResponse.Indicateurs;
import com.oliveconnect.statistique.dto.TableauDeBordResponse.PointTendance;
import com.oliveconnect.statistique.dto.TableauDeBordResponse.PressoirStat;
import com.oliveconnect.statistique.dto.TableauDeBordResponse.VergerStat;
import com.oliveconnect.statistique.entity.StatistiqueAgregee;
import com.oliveconnect.statistique.entity.TypeStatistique;
import com.oliveconnect.statistique.repository.StatistiqueAgregeeRepository;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.service.VergerService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.oliveconnect.statistique.service.StatistiqueAggregationService.PERIODE_FORMAT;

/**
 * Lecture du tableau de bord (distinct du job de recalcul) : trois requêtes au
 * plus — les documents du mois ({periode}), la tendance sur 6 mois (index
 * {type, cibleId, periode}), puis les noms des vergers en une requête $in.
 */
@Service
public class StatistiqueQueryService {

    static final int MOIS_TENDANCE = 6;

    private final StatistiqueAgregeeRepository statistiqueRepository;
    private final VergerService vergerService;
    private final PressoirService pressoirService;

    public StatistiqueQueryService(StatistiqueAgregeeRepository statistiqueRepository, VergerService vergerService,
                                   PressoirService pressoirService) {
        this.statistiqueRepository = statistiqueRepository;
        this.vergerService = vergerService;
        this.pressoirService = pressoirService;
    }

    /**
     * @param pressoirIdResponsable null : vue globale ; sinon vue limitée au pressoir
     *                              du responsable connecté.
     */
    public TableauDeBordResponse tableauDeBord(String periodeDemandee, String pressoirIdResponsable) {
        YearMonth mois = mois(periodeDemandee);
        String periode = mois.format(PERIODE_FORMAT);
        String precedente = mois.minusMonths(1).format(PERIODE_FORMAT);
        boolean vuePressoir = pressoirIdResponsable != null;
        TypeStatistique typeKpi = vuePressoir ? TypeStatistique.PRESSOIR : TypeStatistique.GLOBAL;
        String cibleKpi = vuePressoir ? pressoirIdResponsable : StatistiqueAgregee.CIBLE_GLOBALE;

        List<StatistiqueAgregee> duMois = statistiqueRepository.findByPeriode(periode);
        Map<String, StatistiqueAgregee> tendanceParMois = statistiqueRepository
                .findTendance(typeKpi, cibleKpi, mois.minusMonths(MOIS_TENDANCE - 1L).format(PERIODE_FORMAT), periode)
                .stream().collect(Collectors.toMap(StatistiqueAgregee::getPeriode, Function.identity()));

        StatistiqueAgregee kpi = duMois.stream()
                .filter(s -> s.getType() == typeKpi && cibleKpi.equals(s.getCibleId())).findFirst().orElse(null);
        List<PointTendance> tendance = mois.minusMonths(MOIS_TENDANCE - 1L).atDay(1).datesUntil(
                        mois.plusMonths(1).atDay(1), java.time.Period.ofMonths(1))
                .map(jour -> {
                    String p = YearMonth.from(jour).format(PERIODE_FORMAT);
                    StatistiqueAgregee s = tendanceParMois.get(p);
                    return new PointTendance(p, s != null ? valeur(s.getQuantiteRecoltee()) : 0,
                            s != null ? valeur(s.getPoidsRecu()) : 0);
                }).toList();

        Map<String, String> nomsPressoirs = pressoirService.findAll().stream()
                .collect(Collectors.toMap(Pressoir::getId, Pressoir::getNom));
        List<PressoirStat> pressoirs = duMois.stream()
                .filter(s -> s.getType() == TypeStatistique.PRESSOIR)
                .filter(s -> !vuePressoir || s.getCibleId().equals(pressoirIdResponsable))
                .map(s -> new PressoirStat(s.getCibleId(), nomsPressoirs.getOrDefault(s.getCibleId(), "Pressoir supprimé"),
                        valeur(s.getPoidsRecu()), s.getNbBennes() != null ? s.getNbBennes() : 0, valeur(s.getCapaciteCumulee()),
                        s.getTauxUtilisationCapacite(), s.getTauxRemplissageBennes(),
                        s.getRepartitionQualite() != null ? s.getRepartitionQualite() : Map.of()))
                .sorted(Comparator.comparingDouble(PressoirStat::poidsRecu).reversed())
                .toList();

        List<VergerStat> vergers = vuePressoir ? List.of() : vergers(duMois);

        Instant calculeLe = duMois.stream().map(StatistiqueAgregee::getCalculeLe).filter(Objects::nonNull)
                .max(Instant::compareTo).orElse(null);
        return new TableauDeBordResponse(periode, vuePressoir ? "PRESSOIR" : "GLOBALE", calculeLe,
                Indicateurs.from(kpi), Indicateurs.from(tendanceParMois.get(precedente)), tendance, pressoirs, vergers);
    }

    /** Classement des vergers du mois : du plus récolté au moins récolté. */
    private List<VergerStat> vergers(List<StatistiqueAgregee> duMois) {
        List<StatistiqueAgregee> stats = duMois.stream().filter(s -> s.getType() == TypeStatistique.VERGER).toList();
        Map<String, String> noms = vergerService.findAllById(stats.stream().map(StatistiqueAgregee::getCibleId).toList())
                .stream().collect(Collectors.toMap(Verger::getId, Verger::getNom));
        return stats.stream()
                .map(s -> new VergerStat(s.getCibleId(), noms.getOrDefault(s.getCibleId(), "Verger supprimé"),
                        valeur(s.getQuantiteRecoltee()), valeur(s.getQuantiteEstimee()),
                        s.getRendementMoyen(), s.getDelaiMoyenCollecteHeures()))
                .sorted(Comparator.comparingDouble(VergerStat::quantiteRecoltee).reversed())
                .toList();
    }

    public List<StatistiqueAgregee> historiqueVerger(String vergerId) {
        return statistiqueRepository.findByTypeAndCibleIdOrderByPeriodeDesc(TypeStatistique.VERGER, vergerId);
    }

    static YearMonth mois(String periode) {
        if (periode == null || periode.isBlank()) {
            return YearMonth.parse(StatistiqueAggregationService.periodeCourante(), PERIODE_FORMAT);
        }
        try {
            return YearMonth.parse(periode, PERIODE_FORMAT);
        } catch (DateTimeParseException e) {
            throw new RequeteInvalideException("Période attendue au format aaaa-mm : " + periode);
        }
    }

    private static double valeur(Double d) {
        return d != null ? d : 0;
    }
}
