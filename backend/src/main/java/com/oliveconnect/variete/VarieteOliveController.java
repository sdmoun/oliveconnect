package com.oliveconnect.variete;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/varietes-olive")
public class VarieteOliveController {

    private final VarieteOliveService service;

    public VarieteOliveController(VarieteOliveService service) {
        this.service = service;
    }

    @GetMapping
    public List<VarieteOlive> findAll() {
        return service.findAll();
    }

    @GetMapping("/{id}")
    public VarieteOlive findById(@PathVariable String id) {
        return service.findById(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMINISTRATEUR','RESPONSABLE_LOGISTIQUE')")
    public ResponseEntity<VarieteOlive> create(@Valid @RequestBody VarieteOlive variete) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(variete));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRATEUR','RESPONSABLE_LOGISTIQUE')")
    public VarieteOlive update(@PathVariable String id, @Valid @RequestBody VarieteOlive variete) {
        return service.update(id, variete);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
