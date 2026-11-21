package com.oliveconnect.variete;

import com.oliveconnect.common.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class VarieteOliveService {

    private final VarieteOliveRepository repository;

    public VarieteOliveService(VarieteOliveRepository repository) {
        this.repository = repository;
    }

    public VarieteOlive create(VarieteOlive variete) {
        return repository.save(variete);
    }

    public List<VarieteOlive> findAll() {
        return repository.findAll();
    }

    public VarieteOlive findById(String id) {
        return repository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("VarieteOlive", id));
    }

    public VarieteOlive update(String id, VarieteOlive payload) {
        VarieteOlive existing = findById(id);
        existing.setNom(payload.getNom());
        existing.setTypeHuile(payload.getTypeHuile());
        existing.setPeriodeMaturiteTypique(payload.getPeriodeMaturiteTypique());
        return repository.save(existing);
    }

    public void delete(String id) {
        repository.deleteById(id);
    }
}
