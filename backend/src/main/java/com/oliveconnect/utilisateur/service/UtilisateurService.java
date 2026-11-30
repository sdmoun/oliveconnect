package com.oliveconnect.utilisateur.service;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.utilisateur.dto.CreateUtilisateurRequest;
import com.oliveconnect.utilisateur.dto.UpdateUtilisateurRequest;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.stream.StreamSupport;

@Service
public class UtilisateurService {

    private final UtilisateurRepository utilisateurRepository;
    private final PasswordEncoder passwordEncoder;

    public UtilisateurService(UtilisateurRepository utilisateurRepository, PasswordEncoder passwordEncoder) {
        this.utilisateurRepository = utilisateurRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public Utilisateur create(CreateUtilisateurRequest request) {
        if (utilisateurRepository.existsByEmail(request.email())) {
            throw new BusinessRuleException("Un compte existe déjà avec cet email");
        }
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom(request.nom());
        utilisateur.setPrenom(request.prenom());
        utilisateur.setEmail(request.email());
        utilisateur.setMotDePasseHash(passwordEncoder.encode(request.motDePasse()));
        utilisateur.setTelephone(request.telephone());
        utilisateur.setRole(request.role());
        utilisateur.setActif(true);
        utilisateur.setDateCreation(Instant.now());

        ProfilUtilisateur profil = new ProfilUtilisateur();
        profil.setCin(request.cin());
        profil.setAdresse(request.adresse());
        profil.setPressoirId(request.pressoirId());
        utilisateur.setProfil(profil);

        return utilisateurRepository.save(utilisateur);
    }

    public Utilisateur findById(String id) {
        return utilisateurRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Utilisateur", id));
    }

    public Utilisateur findByEmail(String email) {
        return utilisateurRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable avec email=" + email));
    }

    public List<Utilisateur> findAll() {
        return utilisateurRepository.findAll();
    }

    public List<Utilisateur> findByRole(RoleUtilisateur role) {
        return utilisateurRepository.findByRole(role);
    }

    /** Requête groupée ($in) : utilisée pour enrichir une liste sans un appel par élément (pas de N+1). */
    public List<Utilisateur> findAllById(Collection<String> ids) {
        return StreamSupport.stream(utilisateurRepository.findAllById(ids).spliterator(), false).toList();
    }

    public Utilisateur update(String id, UpdateUtilisateurRequest request) {
        Utilisateur utilisateur = findById(id);
        utilisateur.setNom(request.nom());
        utilisateur.setPrenom(request.prenom());
        utilisateur.setTelephone(request.telephone());
        if (utilisateur.getProfil() == null) {
            utilisateur.setProfil(new ProfilUtilisateur());
        }
        utilisateur.getProfil().setCin(request.cin());
        utilisateur.getProfil().setAdresse(request.adresse());
        return utilisateurRepository.save(utilisateur);
    }

    public void setActif(String id, boolean actif) {
        Utilisateur utilisateur = findById(id);
        utilisateur.setActif(actif);
        utilisateurRepository.save(utilisateur);
    }
}
