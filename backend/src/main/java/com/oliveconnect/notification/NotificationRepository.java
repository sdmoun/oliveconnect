package com.oliveconnect.notification;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface NotificationRepository extends MongoRepository<Notification, String> {

    List<Notification> findByDestinataireIdOrderByDateEnvoiDesc(String destinataireId);

    List<Notification> findByDestinataireIdAndLueFalse(String destinataireId);

    long countByDestinataireIdAndLueFalse(String destinataireId);
}
