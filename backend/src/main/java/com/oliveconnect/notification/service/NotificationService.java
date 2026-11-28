package com.oliveconnect.notification.service;

import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.notification.entity.Notification;
import com.oliveconnect.notification.repository.NotificationRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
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

    public Notification marquerLue(String id) {
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Notification", id));
        notification.setLue(true);
        return notificationRepository.save(notification);
    }
}
