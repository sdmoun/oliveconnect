package com.oliveconnect.notification.service;

import com.oliveconnect.common.exception.AccessDeniedBusinessException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.notification.entity.Notification;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.notification.repository.NotificationRepository;
import com.oliveconnect.pressoir.service.CapaciteAnnonceeEvent;
import com.oliveconnect.pressoir.service.PressoirPresquePleinEvent;
import com.oliveconnect.security.CurrentUserProvider;
import com.oliveconnect.utilisateur.service.DemandeCompteCreeeEvent;
import com.oliveconnect.utilisateur.service.UtilisateurService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final CurrentUserProvider currentUserProvider;
    private final UtilisateurService utilisateurService;

    public NotificationService(NotificationRepository notificationRepository, CurrentUserProvider currentUserProvider,
                               UtilisateurService utilisateurService) {
        this.notificationRepository = notificationRepository;
        this.currentUserProvider = currentUserProvider;
        this.utilisateurService = utilisateurService;
    }

    public Notification envoyer(String destinataireId, String typeEvenement, String message) {
        Notification notification = new Notification();
        notification.setDestinataireId(destinataireId);
        notification.setTypeEvenement(typeEvenement);
        notification.setMessage(message);
        notification.setDateEnvoi(Instant.now());
        return notificationRepository.save(notification);
    }

    /** Même message pour plusieurs destinataires : une seule écriture (insertMany), pas une par destinataire. */
    public List<Notification> envoyerATous(Collection<String> destinataireIds, String typeEvenement, String message) {
        Instant maintenant = Instant.now();
        List<Notification> notifications = destinataireIds.stream().map(destinataireId -> {
            Notification notification = new Notification();
            notification.setDestinataireId(destinataireId);
            notification.setTypeEvenement(typeEvenement);
            notification.setMessage(message);
            notification.setDateEnvoi(maintenant);
            return notification;
        }).toList();
        return notifications.isEmpty() ? notifications : notificationRepository.saveAll(notifications);
    }

    /**
     * Événement à traiter par la coopérative (nouvelle demande, nouvelle alerte,
     * annulation) : tous les responsables de collecte actifs sont notifiés.
     */
    public List<Notification> notifierResponsablesCollecte(String typeEvenement, String message) {
        return envoyerATous(utilisateurService.findIdsResponsablesCollecteActifs(), typeEvenement, message);
    }

    /** Un agriculteur s'est inscrit : chaque administrateur actif est invité à valider sa demande. */
    @EventListener
    public void surDemandeCompte(DemandeCompteCreeeEvent evenement) {
        envoyerATous(utilisateurService.findIdsAdministrateursActifs(), "DEMANDE_COMPTE",
                "Nouvelle demande de compte agriculteur : " + evenement.prenom() + " " + evenement.nom()
                        + " (" + evenement.email() + "). À valider dans l'écran Comptes.");
    }

    /** Capacité de traitement communiquée par un pressoir : les responsables de collecte planifient en conséquence. */
    @EventListener
    public void surCapaciteAnnoncee(CapaciteAnnonceeEvent evenement) {
        String jour = FuseauMetier.formaterJour(evenement.jour().atStartOfDay(FuseauMetier.ZONE).toInstant());
        String message;
        if (evenement.capaciteAnnoncee() == null) {
            message = evenement.pressoirNom() + " : capacité habituelle rétablie le " + jour + " ("
                    + kg(evenement.capaciteHabituelle()) + ").";
        } else if (evenement.capaciteAnnoncee() == 0) {
            message = evenement.pressoirNom() + " sera fermé le " + jour
                    + (evenement.motif() != null ? " (" + evenement.motif() + ")" : "") + " : aucune benne ne pourra y être reçue.";
        } else {
            message = evenement.pressoirNom() + " : capacité de traitement le " + jour + " = " + kg(evenement.capaciteAnnoncee())
                    + " (habituellement " + kg(evenement.capaciteHabituelle()) + ")"
                    + (evenement.motif() != null ? ", " + evenement.motif() : "") + ".";
        }
        notifierResponsablesCollecte("CAPACITE_PRESSOIR", message);
    }

    /** Un pressoir approche de sa capacité du jour : orienter ou reporter les bennes suivantes. */
    @EventListener
    public void surPressoirPresquePlein(PressoirPresquePleinEvent evenement) {
        notifierResponsablesCollecte("PRESSOIR_PRESQUE_PLEIN", evenement.pressoirNom() + " est presque plein aujourd'hui : "
                + kg(evenement.poidsRecu()) + " reçus sur " + kg(evenement.capacite()) + ", il reste "
                + kg(Math.max(0, evenement.capacite() - evenement.poidsRecu())) + ".");
    }

    private static String kg(double quantite) {
        return (quantite == Math.rint(quantite) ? String.valueOf((long) quantite) : String.valueOf(quantite)) + " kg";
    }

    public List<Notification> findByDestinataire(String destinataireId) {
        return notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(destinataireId);
    }

    public long compterNonLues(String destinataireId) {
        return notificationRepository.countByDestinataireIdAndLueFalse(destinataireId);
    }

    /**
     * Ouverture du panneau de notifications : tout ce que l'utilisateur courant a reçu
     * est considéré comme consulté. Le destinataire vient du jeton (CurrentUserProvider),
     * jamais d'un paramètre : impossible de marquer les notifications de quelqu'un d'autre.
     */
    public long marquerToutesLues() {
        return notificationRepository.marquerToutesLues(currentUserProvider.get().id());
    }

    /** Vérifie destinataireId pour tous les rôles, pas seulement AGRICULTEUR : une notification n'appartient qu'à son destinataire. */
    public Notification marquerLue(String id) {
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Notification", id));
        String currentUserId = currentUserProvider.get().id();
        if (!notification.getDestinataireId().equals(currentUserId)) {
            throw new AccessDeniedBusinessException("Cette notification n'appartient pas à l'utilisateur courant");
        }
        notification.setLue(true);
        return notificationRepository.save(notification);
    }
}
