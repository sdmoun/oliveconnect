package com.oliveconnect.ressource.service;

import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.ressource.dto.CreateRessourceRequest;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.repository.RessourceRepository;
import com.oliveconnect.tournee.repository.TourneeRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.StreamSupport;

@Service
public class RessourceService {

    private static final Set<StatutTournee> STATUTS_OCCUPANTS = Set.of(StatutTournee.PLANIFIEE, StatutTournee.EN_COURS);

    private final RessourceRepository ressourceRepository;
    private final TourneeRepository tourneeRepository;

    public RessourceService(RessourceRepository ressourceRepository, TourneeRepository tourneeRepository) {
        this.ressourceRepository = ressourceRepository;
        this.tourneeRepository = tourneeRepository;
    }

    public Ressource create(CreateRessourceRequest request) {
        Ressource ressource = new Ressource();
        ressource.setType(request.type());
        ressource.setLibelle(request.libelle());
        ressource.setResponsableLogistiqueId(request.responsableLogistiqueId());
        ressource.setStatut(StatutRessource.DISPONIBLE);
        if (request.attributsSpecifiques() != null) {
            ressource.setAttributsSpecifiques(request.attributsSpecifiques());
        }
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
        return candidats.stream().filter(ressource -> estDisponible(ressource, date)).toList();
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

    public Ressource changerStatut(String id, StatutRessource statut) {
        Ressource ressource = findById(id);
        ressource.setStatut(statut);
        return ressourceRepository.save(ressource);
    }
}
