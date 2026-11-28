package com.oliveconnect.variete.controller;

import com.oliveconnect.variete.dto.CreateVarieteOliveRequest;
import com.oliveconnect.variete.dto.UpdateVarieteOliveRequest;
import com.oliveconnect.variete.dto.VarieteOliveResponse;
import com.oliveconnect.variete.entity.VarieteOlive;
import com.oliveconnect.variete.service.VarieteOliveService;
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
    public List<VarieteOliveResponse> findAll() {
        return service.findAll().stream().map(VarieteOliveResponse::from).toList();
    }

    @GetMapping("/{id}")
    public VarieteOliveResponse findById(@PathVariable String id) {
        return VarieteOliveResponse.from(service.findById(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMINISTRATEUR','RESPONSABLE_LOGISTIQUE')")
    public ResponseEntity<VarieteOliveResponse> create(@Valid @RequestBody CreateVarieteOliveRequest request) {
        VarieteOlive created = service.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(VarieteOliveResponse.from(created));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRATEUR','RESPONSABLE_LOGISTIQUE')")
    public VarieteOliveResponse update(@PathVariable String id, @Valid @RequestBody UpdateVarieteOliveRequest request) {
        return VarieteOliveResponse.from(service.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
