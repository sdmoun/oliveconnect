package com.oliveconnect.config;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;

/** Crée un compte administrateur par défaut au premier démarrage (base vide). */
@Configuration
public class DataSeedingConfig {

    private static final Logger log = LoggerFactory.getLogger(DataSeedingConfig.class);

    @Bean
    public CommandLineRunner seedAdministrateur(
            UtilisateurRepository utilisateurRepository,
            PasswordEncoder passwordEncoder,
            @Value("${oliveconnect.admin.email:admin@oliveconnect.tn}") String adminEmail,
            @Value("${oliveconnect.admin.mot-de-passe:AdminOlive2026!}") String adminPassword
    ) {
        return args -> {
            if (utilisateurRepository.existsByEmail(adminEmail)) {
                return;
            }
            Utilisateur admin = new Utilisateur();
            admin.setNom("Admin");
            admin.setPrenom("OliveConnect");
            admin.setEmail(adminEmail);
            admin.setMotDePasseHash(passwordEncoder.encode(adminPassword));
            admin.setRole(RoleUtilisateur.ADMINISTRATEUR);
            admin.setActif(true);
            admin.setDateCreation(Instant.now());
            admin.setProfil(new ProfilUtilisateur());
            utilisateurRepository.save(admin);
            log.info("Compte administrateur initial créé: {}", adminEmail);
        };
    }
}
