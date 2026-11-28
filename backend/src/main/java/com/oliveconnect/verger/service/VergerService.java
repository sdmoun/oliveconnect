package com.oliveconnect.verger.service;

import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.variete.entity.VarieteOlive;
import com.oliveconnect.variete.service.VarieteOliveService;
import com.oliveconnect.verger.dto.CreateVergerRequest;
import com.oliveconnect.verger.dto.ParcelleDto;
import com.oliveconnect.verger.entity.Parcelle;
import com.oliveconnect.verger.entity.VarieteSnapshot;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.repository.VergerRepository;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class VergerService {

    private final VergerRepository vergerRepository;
    private final VarieteOliveService varieteOliveService;

    public VergerService(VergerRepository vergerRepository, VarieteOliveService varieteOliveService) {
        this.vergerRepository = vergerRepository;
        this.varieteOliveService = varieteOliveService;
    }

    public Verger create(CreateVergerRequest request) {
        Verger verger = new Verger();
        verger.setNom(request.nom());
        verger.setAgriculteurId(request.agriculteurId());
        verger.setLocalisation(request.localisation().toGeoJsonPoint());
        verger.setSuperficie(request.superficie());
        verger.setStatut(StatutVerger.EN_ATTENTE);
        verger.setDateCreation(Instant.now());
        if (request.parcelles() != null) {
            verger.setParcelles(request.parcelles().stream().map(this::toParcelle).toList());
        }
        return vergerRepository.save(verger);
    }

    private Parcelle toParcelle(ParcelleDto dto) {
        Parcelle parcelle = new Parcelle();
        parcelle.setId(dto.id() != null ? dto.id() : UUID.randomUUID().toString());
        parcelle.setNom(dto.nom());
        parcelle.setSuperficie(dto.superficie());
        parcelle.setNombreArbres(dto.nombreArbres());
        parcelle.setNiveauMaturite(dto.niveauMaturite());
        if (dto.varieteId() != null) {
            VarieteOlive variete = varieteOliveService.findById(dto.varieteId());
            parcelle.setVariete(new VarieteSnapshot(variete.getId(), variete.getNom()));
        }
        return parcelle;
    }

    public Verger findById(String id) {
        return vergerRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Verger", id));
    }

    public List<Verger> findAll() {
        return vergerRepository.findAll();
    }

    public List<Verger> findByAgriculteur(String agriculteurId) {
        return vergerRepository.findByAgriculteurId(agriculteurId);
    }

    public List<Verger> findByStatut(StatutVerger statut) {
        return vergerRepository.findByStatut(statut);
    }

    public List<Verger> findProche(double longitude, double latitude, double rayonKm) {
        Point point = new Point(longitude, latitude);
        Distance distance = new Distance(rayonKm, Metrics.KILOMETERS);
        return vergerRepository.findByLocalisationNear(point, distance);
    }

    public Verger updateStatut(String id, StatutVerger statut) {
        Verger verger = findById(id);
        verger.setStatut(statut);
        return vergerRepository.save(verger);
    }

    public Verger updateNiveauMaturite(String id, double niveauMaturite) {
        Verger verger = findById(id);
        verger.setNiveauMaturite(niveauMaturite);
        if (niveauMaturite >= 0.8 && verger.getStatut() == StatutVerger.EN_ATTENTE) {
            verger.setStatut(StatutVerger.MATURITE_OPTIMALE);
        }
        return vergerRepository.save(verger);
    }
}
