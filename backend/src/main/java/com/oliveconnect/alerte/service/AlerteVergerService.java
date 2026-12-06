package com.oliveconnect.alerte.service;

import com.oliveconnect.alerte.dto.CreateAlerteRequest;
import com.oliveconnect.alerte.entity.AlerteVerger;
import com.oliveconnect.alerte.entity.VergerSnapshot;
import com.oliveconnect.alerte.repository.AlerteVergerRepository;
import com.oliveconnect.common.enums.StatutAlerte;
import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.common.enums.TypeAlerte;
import com.oliveconnect.common.exception.AccessDeniedBusinessException;
import com.oliveconnect.common.exception.BusinessRuleException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.notification.service.NotificationService;
import com.oliveconnect.security.CurrentUser;
import com.oliveconnect.security.CurrentUserProvider;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.service.UtilisateurService;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.service.VergerService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class AlerteVergerService {

    private final AlerteVergerRepository alerteRepository;
    private final VergerService vergerService;
    private final NotificationService notificationService;
    private final CurrentUserProvider currentUserProvider;
    private final UtilisateurService utilisateurService;

    public AlerteVergerService(AlerteVergerRepository alerteRepository, VergerService vergerService,
                                NotificationService notificationService, CurrentUserProvider currentUserProvider,
                                UtilisateurService utilisateurService) {
        this.alerteRepository = alerteRepository;
        this.vergerService = vergerService;
        this.notificationService = notificationService;
        this.currentUserProvider = currentUserProvider;
        this.utilisateurService = utilisateurService;
    }

    public AlerteVerger signaler(String agriculteurId, CreateAlerteRequest request) {
        Verger verger = vergerService.findById(request.vergerId());

        AlerteVerger alerte = new AlerteVerger();
        alerte.setVergerId(verger.getId());
        alerte.setVergerSnapshot(new VergerSnapshot(verger.getNom(), verger.getLocalisation()));
        alerte.setAgriculteurId(agriculteurId);
        alerte.setType(request.type());
        alerte.setDescription(request.description());
        alerte.setGeolocalisation(request.geolocalisation().toGeoJsonPoint());
        alerte.setStatut(StatutAlerte.NOUVELLE);
        alerte.setDateSignalement(Instant.now());
        AlerteVerger saved = alerteRepository.save(alerte);

        if (request.type() != TypeAlerte.MATURITE_OPTIMALE) {
            vergerService.updateStatut(verger.getId(), StatutVerger.PROBLEME_SIGNALE);
        } else {
            vergerService.updateStatut(verger.getId(), StatutVerger.MATURITE_OPTIMALE);
        }

        // L'agriculteur, lui, reçoit un message éphémère à l'écran (pas de notification stockée).
        Utilisateur agriculteur = utilisateurService.findById(agriculteurId);
        notificationService.notifierResponsablesCollecte("ALERTE_SIGNALEE",
                "Nouvelle alerte « " + libelle(request.type()) + " » signalée par " + agriculteur.getPrenom() + " "
                        + agriculteur.getNom() + " sur le verger « " + verger.getNom() + " » : " + resume(request.description()));
        return saved;
    }

    private static String libelle(TypeAlerte type) {
        return switch (type) {
            case MATURITE_OPTIMALE -> "Maturité optimale";
            case PLUIE -> "Pluie";
            case RAVAGEUR -> "Ravageur";
            case AUTRE -> "Autre";
        };
    }

    /** Description tronquée : la notification reste lisible dans le panneau, le détail est sur l'écran Alertes. */
    private static String resume(String description) {
        String texte = description == null ? "" : description.strip();
        return texte.length() <= 120 ? texte : texte.substring(0, 117) + "…";
    }

    public AlerteVerger findById(String id) {
        return alerteRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("AlerteVerger", id));
    }

    /** Utilisé par l'endpoint exposé : applique le contrôle de propriété pour un AGRICULTEUR. */
    public AlerteVerger findByIdVisible(String id) {
        AlerteVerger alerte = findById(id);
        CurrentUser currentUser = currentUserProvider.get();
        if (currentUser.isAgriculteur() && !alerte.getAgriculteurId().equals(currentUser.id())) {
            throw new AccessDeniedBusinessException("Cette alerte n'appartient pas à l'utilisateur courant");
        }
        return alerte;
    }

    public List<AlerteVerger> findAll() {
        return alerteRepository.findAllByOrderByDateSignalementDesc();
    }

    /**
     * File de traitement (RESPONSABLE_COLLECTE) : les NOUVELLE d'abord (encore à
     * traiter), puis le reste — dans chaque groupe, les plus récentes en premier.
     * Deux requêtes triées puis concaténées plutôt qu'une agrégation : un tri par
     * priorité de statut n'est pas exprimable par un simple index Mongo (pas
     * d'ordre total sur l'enum), donc pas de requête triée unique possible ici.
     */
    public List<AlerteVerger> findAllPourFile() {
        List<AlerteVerger> nouvelles = alerteRepository.findByStatutOrderByDateSignalementDesc(StatutAlerte.NOUVELLE);
        List<AlerteVerger> autres = alerteRepository.findByStatutNotOrderByDateSignalementDesc(StatutAlerte.NOUVELLE);
        List<AlerteVerger> file = new ArrayList<>(nouvelles);
        file.addAll(autres);
        return file;
    }

    public List<AlerteVerger> findOuvertes() {
        return alerteRepository.findByStatutInOrderByDateSignalementDesc(
                List.of(StatutAlerte.NOUVELLE, StatutAlerte.EN_COURS_TRAITEMENT));
    }

    /**
     * Solution « aucune demande de récolte » d'une alerte MATURITE_OPTIMALE / RAVAGEUR :
     * l'agriculteur est invité à déclarer sa récolte (notification) et l'alerte passe
     * « prise en charge ». Seul l'agriculteur peut déclarer une récolte sur son verger.
     */
    public AlerteVerger inviterDeclaration(String id, String responsableId) {
        AlerteVerger alerte = findById(id);
        if (alerte.getStatut() != StatutAlerte.NOUVELLE && alerte.getStatut() != StatutAlerte.EN_COURS_TRAITEMENT) {
            throw new BusinessRuleException("Cette alerte est déjà clôturée");
        }
        String raison = alerte.getType() == TypeAlerte.RAVAGEUR
                ? "suite à votre signalement de ravageurs, une récolte anticipée est conseillée"
                : "vos olives sont à maturité optimale";
        notificationService.envoyer(alerte.getAgriculteurId(), "INVITATION_RECOLTE",
                "La coopérative vous invite à déclarer une récolte sur le verger « "
                        + alerte.getVergerSnapshot().getNom() + " » : " + raison + ".");
        if (alerte.getStatut() == StatutAlerte.NOUVELLE) {
            alerte.setStatut(StatutAlerte.EN_COURS_TRAITEMENT);
            alerte.setTraitePar(responsableId);
            alerte.setDateTraitement(Instant.now());
            alerte = alerteRepository.save(alerte);
        }
        return alerte;
    }

    public List<AlerteVerger> findByStatut(StatutAlerte statut) {
        return alerteRepository.findByStatutOrderByDateSignalementDesc(statut);
    }

    public List<AlerteVerger> findByAgriculteur(String agriculteurId) {
        return alerteRepository.findByAgriculteurId(agriculteurId);
    }

    /**
     * EN_COURS_TRAITEMENT est une prise en charge intermédiaire (l'agriculteur n'a
     * pas besoin d'être notifié qu'on regarde son signalement) ; seule une décision
     * finale (TRAITEE/IGNOREE) déclenche la notification.
     */
    public AlerteVerger traiter(String id, String responsableId, StatutAlerte nouveauStatut) {
        AlerteVerger alerte = findById(id);
        alerte.setStatut(nouveauStatut);
        alerte.setTraitePar(responsableId);
        alerte.setDateTraitement(Instant.now());
        AlerteVerger saved = alerteRepository.save(alerte);
        if (nouveauStatut == StatutAlerte.TRAITEE || nouveauStatut == StatutAlerte.IGNOREE) {
            notificationService.envoyer(
                    alerte.getAgriculteurId(), "ALERTE_TRAITEE",
                    "Votre signalement sur le verger « " + alerte.getVergerSnapshot().getNom() + " » a été "
                            + (nouveauStatut == StatutAlerte.TRAITEE ? "traité" : "ignoré")
            );
        }
        return saved;
    }
}
