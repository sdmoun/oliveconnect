package com.oliveconnect.utilisateur.repository;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutCompte;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface UtilisateurRepository extends MongoRepository<Utilisateur, String> {

    Optional<Utilisateur> findByEmail(String email);

    boolean existsByEmail(String email);

    List<Utilisateur> findByRole(RoleUtilisateur role);

    List<Utilisateur> findByActif(boolean actif);

    List<Utilisateur> findByRoleAndActif(RoleUtilisateur role, boolean actif);

    /** Écran admin « Comptes » — section demandes en attente. */
    List<Utilisateur> findByRoleAndStatutCompte(RoleUtilisateur role, StatutCompte statutCompte);

    /** Un pressoir = un compte : le compte responsable déjà rattaché à ce pressoir, s'il existe. */
    Optional<Utilisateur> findFirstByRoleAndProfilPressoirId(RoleUtilisateur role, String pressoirId);
}
