package com.oliveconnect.variete.service;

import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.variete.dto.CreateVarieteOliveRequest;
import com.oliveconnect.variete.dto.UpdateVarieteOliveRequest;
import com.oliveconnect.variete.entity.VarieteOlive;
import com.oliveconnect.variete.repository.VarieteOliveRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class VarieteOliveService {

    private final VarieteOliveRepository repository;

    public VarieteOliveService(VarieteOliveRepository repository) {
        this.repository = repository;
    }

    public VarieteOlive create(CreateVarieteOliveRequest request) {
        VarieteOlive variete = new VarieteOlive();
        variete.setNom(request.nom());
        variete.setTypeHuile(request.typeHuile());
        variete.setPeriodeMaturiteTypique(request.periodeMaturiteTypique());
        return repository.save(variete);
    }

    public List<VarieteOlive> findAll() {
        return repository.findAll();
    }

    public VarieteOlive findById(String id) {
        return repository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("VarieteOlive", id));
    }

    public VarieteOlive update(String id, UpdateVarieteOliveRequest request) {
        VarieteOlive existing = findById(id);
        existing.setNom(request.nom());
        existing.setTypeHuile(request.typeHuile());
        existing.setPeriodeMaturiteTypique(request.periodeMaturiteTypique());
        return repository.save(existing);
    }

    public void delete(String id) {
        repository.deleteById(id);
    }
}
