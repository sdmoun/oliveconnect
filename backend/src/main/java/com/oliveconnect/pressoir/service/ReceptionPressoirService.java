package com.oliveconnect.pressoir.service;

import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.pressoir.dto.CreateReceptionRequest;
import com.oliveconnect.pressoir.entity.ReceptionPressoir;
import com.oliveconnect.pressoir.repository.ReceptionPressoirRepository;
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
