package com.oliveconnect.pressoir.service;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.pressoir.dto.CreateReceptionRequest;
import com.oliveconnect.pressoir.entity.ReceptionPressoir;
import com.oliveconnect.pressoir.repository.ReceptionPressoirRepository;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class ReceptionPressoirService {

    private final ReceptionPressoirRepository receptionRepository;
    private final PressoirService pressoirService;

    public ReceptionPressoirService(ReceptionPressoirRepository receptionRepository, PressoirService pressoirService) {
        this.receptionRepository = receptionRepository;
        this.pressoirService = pressoirService;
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

    public ReceptionPressoir enregistrer(String pressoirId, String responsablePressoirId, CreateReceptionRequest request) {
        pressoirService.decrementerCapacite(pressoirId, request.poids());

        ReceptionPressoir reception = new ReceptionPressoir();
        reception.setPressoirId(pressoirId);
        reception.setTourneeId(request.tourneeId());
        reception.setBenneRessourceId(request.benneRessourceId());
        reception.setPoids(request.poids());
        reception.setQualite(request.qualite());
        reception.setResponsablePressoirId(responsablePressoirId);
        reception.setDateReception(Instant.now());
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
