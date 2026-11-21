package com.oliveconnect.utilisateur;

import com.oliveconnect.common.enums.RoleUtilisateur;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface UtilisateurRepository extends MongoRepository<Utilisateur, String> {

    Optional<Utilisateur> findByEmail(String email);

    boolean existsByEmail(String email);

    List<Utilisateur> findByRole(RoleUtilisateur role);

    List<Utilisateur> findByRoleAndActifTrue(RoleUtilisateur role);
}
