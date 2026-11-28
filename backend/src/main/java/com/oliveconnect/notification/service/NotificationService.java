package com.oliveconnect.notification.service;

import com.oliveconnect.common.exception.AccessDeniedBusinessException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.notification.entity.Notification;
import com.oliveconnect.notification.repository.NotificationRepository;
import com.oliveconnect.security.CurrentUserProvider;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final CurrentUserProvider currentUserProvider;

    public NotificationService(NotificationRepository notificationRepository, CurrentUserProvider currentUserProvider) {
        this.notificationRepository = notificationRepository;
        this.currentUserProvider = currentUserProvider;
    }

    public Notification envoyer(String destinataireId, String typeEvenement, String message) {
        Notification notification = new Notification();
        notification.setDestinataireId(destinataireId);
        notification.setTypeEvenement(typeEvenement);
        notification.setMessage(message);
        notification.setDateEnvoi(Instant.now());
        return notificationRepository.save(notification);
    }

    public List<Notification> findByDestinataire(String destinataireId) {
        return notificationRepository.findByDestinataireIdOrderByDateEnvoiDesc(destinataireId);
    }

    public long compterNonLues(String destinataireId) {
        return notificationRepository.countByDestinataireIdAndLueFalse(destinataireId);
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
