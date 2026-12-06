package com.oliveconnect.notification.repository;

import com.oliveconnect.notification.entity.Notification;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.Update;

import java.util.List;

public interface NotificationRepository extends MongoRepository<Notification, String> {

    List<Notification> findByDestinataireIdOrderByDateEnvoiDesc(String destinataireId);

    List<Notification> findByDestinataireIdAndLueFalse(String destinataireId);

    long countByDestinataireIdAndLueFalse(String destinataireId);

    /**
     * Marque toutes les notifications non lues d'un utilisateur comme lues, en une seule
     * mise à jour atomique côté MongoDB (updateMany), sans les charger en mémoire.
     * Filtre servi par l'index composé {destinataireId: 1, lue: 1}.
     *
     * @return le nombre de notifications modifiées
     */
    @Query("{ 'destinataireId': ?0, 'lue': false }")
    @Update("{ '$set': { 'lue': true } }")
    long marquerToutesLues(String destinataireId);
}
