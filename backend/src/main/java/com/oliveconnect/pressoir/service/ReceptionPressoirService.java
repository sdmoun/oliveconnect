package com.oliveconnect.pressoir.service;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.pressoir.dto.CreateReceptionRequest;
import com.oliveconnect.pressoir.entity.ReceptionPressoir;
import com.oliveconnect.pressoir.repository.ReceptionPressoirRepository;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.service.TourneeService;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Set;

@Service
public class ReceptionPressoirService {

    private static final Set<StatutTournee> STATUTS_AUTORISES = Set.of(StatutTournee.EN_COURS, StatutTournee.TERMINEE);

    private final ReceptionPressoirRepository receptionRepository;
    private final PressoirService pressoirService;
    private final TourneeService tourneeService;

    public ReceptionPressoirService(ReceptionPressoirRepository receptionRepository, PressoirService pressoirService,
                                     TourneeService tourneeService) {
        this.receptionRepository = receptionRepository;
        this.pressoirService = pressoirService;
        this.tourneeService = tourneeService;
    }

    /**
     * Diagramme de classes : ResponsablePressoir "1" --> "1" Pressoir — un
     * RESPONSABLE_PRESSOIR ne peut enregistrer une réception que sur son propre
     * pressoir, quel que soit l'id demandé dans l'URL (sinon IDOR : n'importe quel
     * responsable pourrait créditer/décrémenter la capacité d'un pressoir qui n'est
     * pas le sien). Un ADMINISTRATEUR n'a pas de pressoir propre : l'id demandé est utilisé tel quel.
     */
    public String pressoirPourResponsable(Utilisateur utilisateur, String idDemande) {
        if (utilisateur.getRole() != RoleUtilisateur.RESPONSABLE_PRESSOIR) {
            return idDemande;
        }
        String pressoirAssigne = utilisateur.getProfil() != null ? utilisateur.getProfil().getPressoirId() : null;
        if (pressoirAssigne == null || pressoirAssigne.isBlank()) {
            throw new BusinessRuleException("Aucun pressoir n'est affecté à ce responsable");
        }
        return pressoirAssigne;
    }

    /**
     * Règle métier : une benne n'est réceptionnée au pressoir qu'une fois la collecte
     * engagée (tournée EN_COURS) ou achevée (TERMINEE — rattrapage d'une réception
     * saisie après coup), jamais pour une tournée encore PLANIFIEE/ANNULEE ; et
     * seulement pour une benne réellement affectée à cette tournée (anti-tampering,
     * même logique que TourneeService.verifierRecolteIdsDeLaTournee pour les récoltes).
     */
    public ReceptionPressoir enregistrer(String pressoirId, String responsablePressoirId, CreateReceptionRequest request) {
        Tournee tournee = tourneeService.findById(request.tourneeId());
        if (!STATUTS_AUTORISES.contains(tournee.getStatut())) {
            throw new BusinessRuleException(
                    "La réception au pressoir n'est possible que pour une tournée EN_COURS ou TERMINEE (statut actuel : "
                            + tournee.getStatut() + ")");
        }
        boolean benneAffectee = tournee.getRessourcesAffectees().stream()
                .anyMatch(a -> a.getType() == TypeRessource.BENNE && a.getRessourceId().equals(request.benneRessourceId()));
        if (!benneAffectee) {
            throw new BusinessRuleException(
                    "La benne " + request.benneRessourceId() + " n'est pas affectée à la tournée " + request.tourneeId());
        }
        // Une benne est pesée une seule fois par tournée : sinon son poids serait compté
        // deux fois (capacité du pressoir et historique faussés). Requête servie par
        // l'index sur tourneeId (quelques réceptions par tournée au plus).
        if (receptionRepository.existsByTourneeIdAndBenneRessourceId(request.tourneeId(), request.benneRessourceId())) {
            throw new BusinessRuleException("Cette benne a déjà été réceptionnée pour cette tournée");
        }

        // Capacité JOURNALIÈRE : la réception compte pour le jour de sa pesée (fuseau métier).
        Instant maintenant = Instant.now();
        pressoirService.reserverCapacite(pressoirId, FuseauMetier.jour(maintenant), request.poids());

        ReceptionPressoir reception = new ReceptionPressoir();
        reception.setPressoirId(pressoirId);
        reception.setTourneeId(request.tourneeId());
        reception.setBenneRessourceId(request.benneRessourceId());
        reception.setPoids(request.poids());
        reception.setQualite(request.qualite());
        reception.setResponsablePressoirId(responsablePressoirId);
        reception.setDateReception(maintenant);
        return receptionRepository.save(reception);
    }

    public ReceptionPressoir findById(String id) {
        return receptionRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("ReceptionPressoir", id));
    }

    public List<ReceptionPressoir> findByPressoir(String pressoirId) {
        return receptionRepository.findByPressoirIdOrderByDateReceptionDesc(pressoirId);
    }

    public List<ReceptionPressoir> findByTournee(String tourneeId) {
        return receptionRepository.findByTourneeId(tourneeId);
    }
}
