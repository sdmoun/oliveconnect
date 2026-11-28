package com.oliveconnect.notification.dto;

import com.oliveconnect.notification.entity.Notification;

import java.time.Instant;

public record NotificationResponse(
        String id,
        String destinataireId,
        String typeEvenement,
        String message,
        boolean lue,
        Instant dateEnvoi
) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(
                n.getId(), n.getDestinataireId(), n.getTypeEvenement(), n.getMessage(), n.isLue(), n.getDateEnvoi()
        );
    }
}
