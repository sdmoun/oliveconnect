package com.oliveconnect.utilisateur.service;

import com.oliveconnect.pressoir.entity.Pressoir;
import org.springframework.dao.DuplicateKeyException;
import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.common.enums.StatutCompte;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.RequeteInvalideException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.pressoir.service.PressoirService;
import com.oliveconnect.security.CurrentUser;
import com.oliveconnect.security.CurrentUserProvider;
import com.oliveconnect.utilisateur.dto.CreateUtilisateurRequest;
import com.oliveconnect.utilisateur.dto.UpdateUtilisateurAdminRequest;
import com.oliveconnect.utilisateur.dto.UpdateUtilisateurRequest;
import com.oliveconnect.utilisateur.entity.ProfilUtilisateur;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.repository.UtilisateurRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.StreamSupport;

@Service
public class UtilisateurService {

    /** AGRICULTEUR est exclu : les agriculteurs s'inscrivent eux-mêmes via /api/auth/inscription. */
    private static final Set<RoleUtilisateur> ROLES_CREABLES_PAR_ADMIN = Set.of(
            RoleUtilisateur.RESPONSABLE_COLLECTE, RoleUtilisateur.CHEF_EQUIPE,
            RoleUtilisateur.RESPONSABLE_LOGISTIQUE, RoleUtilisateur.RESPONSABLE_PRESSOIR,
            RoleUtilisateur.ADMINISTRATEUR
    );

    private final UtilisateurRepository utilisateurRepository;
    private final PasswordEncoder passwordEncoder;
    private final PressoirService pressoirService;
    private final CurrentUserProvider currentUserProvider;
    private final ApplicationEventPublisher evenements;

    public UtilisateurService(UtilisateurRepository utilisateurRepository, PasswordEncoder passwordEncoder,
                               PressoirService pressoirService, CurrentUserProvider currentUserProvider,
                               ApplicationEventPublisher evenements) {
        this.utilisateurRepository = utilisateurRepository;
        this.passwordEncoder = passwordEncoder;
        this.pressoirService = pressoirService;
        this.currentUserProvider = currentUserProvider;
        this.evenements = evenements;
    }

    /**
     * Self-registration (POST /api/auth/inscription) : toujours un AGRICULTEUR,
     * aucune restriction de rôle à vérifier ici. Le compte est créé inactif, en
     * attente de validation par un administrateur (écran « Comptes ») — il ne
     * peut pas se connecter tant que validerDemande() n'a pas été appelé.
     * Les administrateurs en sont notifiés (DemandeCompteCreeeEvent).
     */
    public Utilisateur create(CreateUtilisateurRequest request) {
        Utilisateur utilisateur = construireUtilisateur(request);
        utilisateur.setActif(false);
        utilisateur.setStatutCompte(StatutCompte.EN_ATTENTE);
        Utilisateur cree = utilisateurRepository.save(utilisateur);
        evenements.publishEvent(new DemandeCompteCreeeEvent(
                cree.getId(), cree.getPrenom(), cree.getNom(), cree.getEmail()));
        return cree;
    }

    /**
     * Création par un administrateur (POST /api/utilisateurs) : rôle limité au
     * personnel (pas AGRICULTEUR, qui s'inscrit lui-même) et pressoir cohérent
     * avec le rôle — contrairement à create(), jamais appelée pour une
     * self-registration. Actif immédiatement : pas de demande à valider, un
     * administrateur a déjà décidé de créer ce compte.
     */
    public Utilisateur creerParAdmin(CreateUtilisateurRequest request) {
        if (!ROLES_CREABLES_PAR_ADMIN.contains(request.role())) {
            throw new RequeteInvalideException(
                    "Rôle non autorisé pour la création d'un compte par un administrateur : " + request.role());
        }
        verifierPressoirCoherentAvecRole(request.role(), request.pressoirId(), null);
        Utilisateur cree = enregistrerUnicitePressoir(construireUtilisateur(request));
        if (cree.getRole() == RoleUtilisateur.RESPONSABLE_PRESSOIR) {
            pressoirService.definirResponsable(cree.getProfil().getPressoirId(), cree.getId());
        }
        return cree;
    }

    /**
     * save() qui traduit la violation de l'index unique partiel
     * {profil.pressoirId} (rôle RESPONSABLE_PRESSOIR) en erreur métier : deux créations
     * simultanées pour le même pressoir passent toutes deux la vérification applicative,
     * l'index n'en laisse passer qu'une.
     */
    private Utilisateur enregistrerUnicitePressoir(Utilisateur utilisateur) {
        try {
            return utilisateurRepository.save(utilisateur);
        } catch (DuplicateKeyException doublon) {
            if (utilisateurRepository.existsByEmail(utilisateur.getEmail()) && utilisateur.getId() == null) {
                throw new BusinessRuleException("Un compte existe déjà avec cet email");
            }
            throw new BusinessRuleException("Ce pressoir a déjà son compte responsable");
        }
    }

    /** Construit l'entité sans la sauvegarder : actif=true/statutCompte=VALIDE par défaut (voir create()). */
    private Utilisateur construireUtilisateur(CreateUtilisateurRequest request) {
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
        utilisateur.setDateCreation(Instant.now());

        ProfilUtilisateur profil = new ProfilUtilisateur();
        profil.setCin(request.cin());
        profil.setAdresse(request.adresse());
        profil.setPressoirId(request.pressoirId());
        utilisateur.setProfil(profil);

        return utilisateur;
    }

    /** Écran admin « Comptes » : demandes d'inscription agriculteur en attente de décision. */
    public List<Utilisateur> findDemandesEnAttente() {
        return utilisateurRepository.findByRoleAndStatutCompte(RoleUtilisateur.AGRICULTEUR, StatutCompte.EN_ATTENTE);
    }

    public void validerDemande(String id) {
        Utilisateur utilisateur = findById(id);
        if (utilisateur.getStatutCompte() != StatutCompte.EN_ATTENTE) {
            throw new BusinessRuleException("Seule une demande EN_ATTENTE peut être validée");
        }
        utilisateur.setStatutCompte(StatutCompte.VALIDE);
        utilisateur.setActif(true);
        utilisateurRepository.save(utilisateur);
    }

    public void refuserDemande(String id) {
        Utilisateur utilisateur = findById(id);
        if (utilisateur.getStatutCompte() != StatutCompte.EN_ATTENTE) {
            throw new BusinessRuleException("Seule une demande EN_ATTENTE peut être refusée");
        }
        utilisateur.setStatutCompte(StatutCompte.REFUSE);
        utilisateur.setActif(false);
        utilisateurRepository.save(utilisateur);
    }

    /**
     * Visite guidée suivie jusqu'au bout ou refusée : elle ne sera plus
     * proposée automatiquement (reste relançable depuis l'aide). Idempotent.
     */
    public void marquerVisiteGuideeVue(String id) {
        Utilisateur utilisateur = findById(id);
        if (!utilisateur.isVisiteGuideeVue()) {
            utilisateur.setVisiteGuideeVue(true);
            utilisateurRepository.save(utilisateur);
        }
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

    /** Destinataires des notifications adressées à la coopérative : les responsables de collecte actifs. */
    public List<String> findIdsResponsablesCollecteActifs() {
        return utilisateurRepository.findByRoleAndActif(RoleUtilisateur.RESPONSABLE_COLLECTE, true).stream()
                .map(Utilisateur::getId)
                .toList();
    }

    /** Destinataires des demandes de compte : les administrateurs actifs. */
    public List<String> findIdsAdministrateursActifs() {
        return utilisateurRepository.findByRoleAndActif(RoleUtilisateur.ADMINISTRATEUR, true).stream()
                .map(Utilisateur::getId)
                .toList();
    }

    public List<Utilisateur> findByRole(RoleUtilisateur role) {
        return utilisateurRepository.findByRole(role);
    }

    /**
     * Liste des comptes (écran admin « Comptes ») : un ADMINISTRATEUR garde les filtres
     * role/actif tels que demandés ; tout autre rôle appelant get endpoint (ex. les
     * dropdowns "chef d'équipe" de planification) ne voit que les CHEF_EQUIPE actifs,
     * quels que soient les paramètres reçus — pas de fuite de la liste complète des comptes.
     */
    public List<Utilisateur> findAllVisible(RoleUtilisateur roleParam, Boolean actifParam) {
        CurrentUser currentUser = currentUserProvider.get();
        if (currentUser.role() != RoleUtilisateur.ADMINISTRATEUR) {
            return utilisateurRepository.findByRoleAndActif(RoleUtilisateur.CHEF_EQUIPE, true);
        }
        if (roleParam != null && actifParam != null) {
            return utilisateurRepository.findByRoleAndActif(roleParam, actifParam);
        }
        if (roleParam != null) {
            return utilisateurRepository.findByRole(roleParam);
        }
        if (actifParam != null) {
            return utilisateurRepository.findByActif(actifParam);
        }
        return utilisateurRepository.findAll();
    }

    /** Requête groupée ($in) : utilisée pour enrichir une liste sans un appel par élément (pas de N+1). */
    public List<Utilisateur> findAllById(Collection<String> ids) {
        return StreamSupport.stream(utilisateurRepository.findAllById(ids).spliterator(), false).toList();
    }

    /** Self-service (PUT /utilisateurs/moi) : ni email ni rôle, pour qu'un utilisateur ne puisse pas s'auto-promouvoir. */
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

    /** Modification par un administrateur : nom, prénom, téléphone, email et rôle. */
    public Utilisateur updateParAdmin(String id, UpdateUtilisateurAdminRequest request) {
        Utilisateur utilisateur = findById(id);
        CurrentUser currentUser = currentUserProvider.get();
        if (currentUser.id().equals(id) && request.role() != RoleUtilisateur.ADMINISTRATEUR) {
            throw new BusinessRuleException(
                    "Vous ne pouvez pas retirer votre propre rôle ADMINISTRATEUR");
        }
        verifierPressoirCoherentAvecRole(request.role(), request.pressoirId(), id);
        if (!request.email().equals(utilisateur.getEmail()) && utilisateurRepository.existsByEmail(request.email())) {
            throw new BusinessRuleException("Un compte existe déjà avec cet email");
        }

        utilisateur.setNom(request.nom());
        utilisateur.setPrenom(request.prenom());
        utilisateur.setTelephone(request.telephone());
        utilisateur.setEmail(request.email());
        String ancienPressoir = utilisateur.getRole() == RoleUtilisateur.RESPONSABLE_PRESSOIR
                && utilisateur.getProfil() != null ? utilisateur.getProfil().getPressoirId() : null;
        utilisateur.setRole(request.role());
        if (utilisateur.getProfil() == null) {
            utilisateur.setProfil(new ProfilUtilisateur());
        }
        utilisateur.getProfil().setPressoirId(request.pressoirId());
        Utilisateur enregistre = enregistrerUnicitePressoir(utilisateur);

        // Référence tenue des deux côtés : le pressoir quitté est libéré, le nouveau pointe vers ce compte.
        String nouveauPressoir = enregistre.getRole() == RoleUtilisateur.RESPONSABLE_PRESSOIR ? request.pressoirId() : null;
        if (ancienPressoir != null && !ancienPressoir.equals(nouveauPressoir)) {
            pressoirService.retirerResponsable(ancienPressoir, id);
        }
        if (nouveauPressoir != null) {
            pressoirService.definirResponsable(nouveauPressoir, id);
        }
        return enregistre;
    }

    /**
     * Invariant : un compte actif ne doit jamais rester EN_ATTENTE/REFUSE —
     * activer via ce chemin générique (plutôt que validerDemande()) doit donc
     * aussi valider la demande, pour qu'il n'y ait qu'un seul état cohérent
     * possible quel que soit le bouton utilisé par l'administrateur.
     */
    public void setActif(String id, boolean actif) {
        CurrentUser currentUser = currentUserProvider.get();
        if (!actif && currentUser.id().equals(id)) {
            throw new BusinessRuleException("Vous ne pouvez pas désactiver votre propre compte");
        }
        Utilisateur utilisateur = findById(id);
        utilisateur.setActif(actif);
        if (actif) {
            utilisateur.setStatutCompte(StatutCompte.VALIDE);
        }
        utilisateurRepository.save(utilisateur);
    }

    /** L'administrateur choisit le nouveau mot de passe ; l'ancien hash n'est jamais relu ni exposé. */
    public void reinitialiserMotDePasse(String id, String nouveauMotDePasse) {
        Utilisateur utilisateur = findById(id);
        utilisateur.setMotDePasseHash(passwordEncoder.encode(nouveauMotDePasse));
        utilisateurRepository.save(utilisateur);
    }

    /**
     * Self-service (PATCH /utilisateurs/moi/mot-de-passe) : contrairement à la
     * réinitialisation par un administrateur, exige l'ancien mot de passe —
     * refusé (400) s'il ne correspond pas, pour qu'une session volée (jeton
     * valide mais mot de passe inconnu de l'attaquant) ne suffise pas à
     * changer le mot de passe et verrouiller le titulaire du compte.
     */
    public void changerMotDePasse(String id, String ancienMotDePasse, String nouveauMotDePasse) {
        Utilisateur utilisateur = findById(id);
        if (!passwordEncoder.matches(ancienMotDePasse, utilisateur.getMotDePasseHash())) {
            throw new RequeteInvalideException("Ancien mot de passe incorrect");
        }
        utilisateur.setMotDePasseHash(passwordEncoder.encode(nouveauMotDePasse));
        utilisateurRepository.save(utilisateur);
    }

    /**
     * Diagramme de classes : ResponsablePressoir "1" --> "1" Pressoir — un pressoir
     * est obligatoire pour ce rôle, et n'a de sens pour aucun autre ; chaque pressoir
     * a son propre compte, et un seul (refus 409 si un autre compte le tient déjà).
     */
    private void verifierPressoirCoherentAvecRole(RoleUtilisateur role, String pressoirId, String idCompte) {
        if (role == RoleUtilisateur.RESPONSABLE_PRESSOIR) {
            if (pressoirId == null || pressoirId.isBlank()) {
                throw new RequeteInvalideException("pressoirId est obligatoire pour le rôle RESPONSABLE_PRESSOIR");
            }
            Pressoir pressoir = pressoirService.findById(pressoirId);
            utilisateurRepository.findFirstByRoleAndProfilPressoirId(RoleUtilisateur.RESPONSABLE_PRESSOIR, pressoirId)
                    .filter(existant -> !existant.getId().equals(idCompte))
                    .ifPresent(existant -> {
                        throw new BusinessRuleException(pressoir.getNom() + " a déjà son compte responsable ("
                                + existant.getEmail() + ") : un pressoir = un compte");
                    });
        } else if (pressoirId != null && !pressoirId.isBlank()) {
            throw new RequeteInvalideException("pressoirId n'est autorisé que pour le rôle RESPONSABLE_PRESSOIR");
        }
    }
}
