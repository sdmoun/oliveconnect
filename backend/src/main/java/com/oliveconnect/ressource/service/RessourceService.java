package com.oliveconnect.ressource.service;

import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.notification.service.NotificationService;
import com.oliveconnect.ressource.dto.CreateRessourceRequest;
import com.oliveconnect.ressource.dto.UpdateRessourceRequest;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.repository.RessourceRepository;
import com.oliveconnect.tournee.entity.AffectationRessource;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.repository.TourneeRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.StreamSupport;

@Service
public class RessourceService {

    private static final Set<StatutTournee> STATUTS_OCCUPANTS = Set.of(StatutTournee.PLANIFIEE, StatutTournee.EN_COURS);

    private final RessourceRepository ressourceRepository;
    private final NotificationService notificationService;
    private final TourneeRepository tourneeRepository;

    public RessourceService(RessourceRepository ressourceRepository, TourneeRepository tourneeRepository,
                            NotificationService notificationService) {
        this.notificationService = notificationService;
        this.ressourceRepository = ressourceRepository;
        this.tourneeRepository = tourneeRepository;
    }

    public Ressource create(CreateRessourceRequest request) {
        Ressource ressource = new Ressource();
        ressource.setType(request.type());
        ressource.setLibelle(request.libelle());
        ressource.setResponsableLogistiqueId(request.responsableLogistiqueId());
        ressource.setStatut(StatutRessource.DISPONIBLE);
        ressource.setAttributsSpecifiques(AttributsRessource.valider(request.type(), request.attributsSpecifiques()));
        return ressourceRepository.save(ressource);
    }

    /** Libellé et attributs propres au type ; le type et le statut ne changent pas ici. */
    public Ressource modifier(String id, UpdateRessourceRequest request) {
        Ressource ressource = findById(id);
        ressource.setLibelle(request.libelle().strip());
        ressource.setAttributsSpecifiques(AttributsRessource.valider(ressource.getType(), request.attributsSpecifiques()));
        return ressourceRepository.save(ressource);
    }

    public Ressource findById(String id) {
        return ressourceRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Ressource", id));
    }

    public List<Ressource> findAll() {
        return ressourceRepository.findAll();
    }

    public List<Ressource> findByType(TypeRessource type) {
        return ressourceRepository.findByType(type);
    }

    /** Dropdown "Benne" de l'écran Réceptions au pressoir : uniquement les bennes au statut DISPONIBLE. */
    public List<Ressource> findBennesDisponibles() {
        return ressourceRepository.findByTypeAndStatut(TypeRessource.BENNE, StatutRessource.DISPONIBLE);
    }

    /** Requête groupée ($in) : utilisée pour enrichir une liste sans un appel par élément (pas de N+1). */
    public List<Ressource> findAllById(Collection<String> ids) {
        return StreamSupport.stream(ressourceRepository.findAllById(ids).spliterator(), false).toList();
    }

    /**
     * Une ressource est disponible pour une date donnée si son statut est
     * DISPONIBLE (état physique) ET si aucune tournée PLANIFIEE ou EN_COURS ce
     * jour-là ne la contient dans ressourcesAffectees — la disponibilité se
     * calcule par jour, pas par créneau horaire : une ressource affectée le
     * matin est considérée indisponible toute la journée, pas seulement sur
     * son créneau précis.
     */
    public List<Ressource> findDisponibles(TypeRessource type, LocalDate date) {
        List<Ressource> candidats = type != null
                ? ressourceRepository.findByTypeAndStatut(type, StatutRessource.DISPONIBLE)
                : ressourceRepository.findByStatut(StatutRessource.DISPONIBLE);
        Map<String, Tournee> occupees = tourneesOccupantParRessource(date, null);
        return candidats.stream().filter(ressource -> !occupees.containsKey(ressource.getId())).toList();
    }

    /**
     * Toutes les ressources avec leur disponibilité exacte au jour demandé, et le motif
     * quand elles ne le sont pas (écran « Ressources » à une date choisie, écran
     * « Planifier / Modifier une tournée »). Deux requêtes au total, quel que soit le
     * nombre de ressources : la liste des ressources, et les tournées occupantes du jour.
     *
     * @param tourneeExclue tournée en cours de modification : ses propres ressources
     *                      ne doivent pas apparaître comme « déjà prises » par elle-même.
     */
    public List<DisponibiliteRessource> disponibilite(LocalDate date, String tourneeExclue) {
        Map<String, Tournee> occupees = tourneesOccupantParRessource(date, tourneeExclue);
        return ressourceRepository.findAll().stream()
                .sorted(Comparator.comparing(Ressource::getType).thenComparing(Ressource::getLibelle))
                .map(ressource -> {
                    if (ressource.getStatut() == StatutRessource.MAINTENANCE) {
                        return new DisponibiliteRessource(ressource, false, "En maintenance", null);
                    }
                    if (ressource.getStatut() == StatutRessource.INDISPONIBLE) {
                        return new DisponibiliteRessource(ressource, false, "Indisponible (hors service)", null);
                    }
                    Tournee tournee = occupees.get(ressource.getId());
                    if (tournee != null) {
                        String motif = tournee.getStatut() == StatutTournee.EN_COURS
                                ? "Mobilisée sur une tournée en cours ce jour-là"
                                : "Déjà affectée à une autre tournée ce jour-là";
                        return new DisponibiliteRessource(ressource, false, motif, tournee.getId());
                    }
                    return new DisponibiliteRessource(ressource, true, null, null);
                })
                .toList();
    }

    /** ressourceId → tournée (PLANIFIEE ou EN_COURS) qui l'occupe ce jour-là, en une seule requête. */
    private Map<String, Tournee> tourneesOccupantParRessource(LocalDate date, String tourneeExclue) {
        Instant debutJour = date.atStartOfDay(FuseauMetier.ZONE).toInstant();
        Instant finJour = date.plusDays(1).atStartOfDay(FuseauMetier.ZONE).toInstant();
        Map<String, Tournee> occupees = new HashMap<>();
        for (Tournee tournee : tourneeRepository.findOccupantesDuJour(STATUTS_OCCUPANTS, debutJour, finJour)) {
            if (tournee.getId().equals(tourneeExclue)) {
                continue;
            }
            for (AffectationRessource affectation : tournee.getRessourcesAffectees()) {
                occupees.putIfAbsent(affectation.getRessourceId(), tournee);
            }
        }
        return occupees;
    }

    public boolean estDisponible(String ressourceId, LocalDate date) {
        return estDisponible(findById(ressourceId), date);
    }

    private boolean estDisponible(Ressource ressource, LocalDate date) {
        if (ressource.getStatut() != StatutRessource.DISPONIBLE) {
            return false;
        }
        Instant debutJour = date.atStartOfDay(FuseauMetier.ZONE).toInstant();
        Instant finJour = date.plusDays(1).atStartOfDay(FuseauMetier.ZONE).toInstant();
        return tourneeRepository
                .findByRessourcesAffecteesRessourceIdAndDateTourneeBetween(ressource.getId(), debutJour, finJour)
                .stream()
                .noneMatch(tournee -> STATUTS_OCCUPANTS.contains(tournee.getStatut()));
    }

    /**
     * Une panne ne se planifie pas : le passage en MAINTENANCE / INDISPONIBLE est toujours
     * accepté, mais les tournées à venir (ou en cours) qui comptent encore sur cette
     * ressource sont renvoyées, et leur responsable de collecte et leur chef d'équipe
     * sont prévenus pour la remplacer. Les nouvelles planifications l'excluent déjà
     * (estDisponible exige le statut DISPONIBLE).
     */
    public ChangementStatut changerStatut(String id, StatutRessource statut) {
        Ressource ressource = findById(id);
        StatutRessource precedent = ressource.getStatut();
        ressource.setStatut(statut);
        Ressource sauvegardee = ressourceRepository.save(ressource);
        if (statut == StatutRessource.DISPONIBLE) {
            return new ChangementStatut(sauvegardee, List.of());
        }
        Instant debutAujourdhui = LocalDate.now(FuseauMetier.ZONE).atStartOfDay(FuseauMetier.ZONE).toInstant();
        List<Tournee> impactees = tourneeRepository
                .findByRessourcesAffecteesRessourceIdAndDateTourneeGreaterThanEqualOrderByDateTourneeAsc(id, debutAujourdhui)
                .stream().filter(t -> STATUTS_OCCUPANTS.contains(t.getStatut())).toList();
        if (precedent == StatutRessource.DISPONIBLE) {
            notifierTourneesImpactees(sauvegardee, impactees);
        }
        return new ChangementStatut(sauvegardee, impactees);
    }

    /**
     * Remplacer une ressource dans une tournée planifiée est le travail de la coopérative :
     * TOUS les responsables de collecte actifs sont prévenus (comme pour une alerte
     * terrain), pas seulement celui qui a planifié — il peut être absent. Chaque chef
     * d'équipe concerné est prévenu pour sa propre tournée.
     */
    private void notifierTourneesImpactees(Ressource ressource, List<Tournee> impactees) {
        if (impactees.isEmpty()) {
            return;
        }
        String etat = ressource.getStatut() == StatutRessource.MAINTENANCE ? "en maintenance" : "hors service";
        List<String> planifiees = impactees.stream().filter(t -> t.getStatut() == StatutTournee.PLANIFIEE)
                .map(t -> FuseauMetier.formaterJour(t.getDateTournee())).toList();
        List<String> enCours = impactees.stream().filter(t -> t.getStatut() == StatutTournee.EN_COURS)
                .map(t -> FuseauMetier.formaterJour(t.getDateTournee())).toList();
        StringBuilder message = new StringBuilder(ressource.getLibelle()).append(" est ").append(etat).append('.');
        if (!planifiees.isEmpty()) {
            message.append(" À remplacer dans ").append(planifiees.size() > 1 ? "les tournées planifiées du " : "la tournée planifiée du ")
                    .append(String.join(", ", planifiees)).append(" (écran Tournées → Modifier).");
        }
        if (!enCours.isEmpty()) {
            message.append(" Elle est aussi mobilisée sur la tournée en cours du ").append(String.join(", ", enCours)).append('.');
        }
        notificationService.notifierResponsablesCollecte("RESSOURCE_INDISPONIBLE", message.toString());

        impactees.stream().map(Tournee::getChefEquipeId).distinct().forEach(chefId -> {
            List<String> jours = impactees.stream().filter(t -> chefId.equals(t.getChefEquipeId()))
                    .map(t -> FuseauMetier.formaterJour(t.getDateTournee())).toList();
            notificationService.envoyer(chefId, "RESSOURCE_INDISPONIBLE", ressource.getLibelle() + " est " + etat
                    + " : elle était prévue pour votre tournée du " + String.join(", ", jours)
                    + ". Le responsable de collecte va la remplacer.");
        });
    }
}
