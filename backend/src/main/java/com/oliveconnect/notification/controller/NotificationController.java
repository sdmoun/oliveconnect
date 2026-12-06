package com.oliveconnect.notification.controller;

import com.oliveconnect.notification.dto.NotificationResponse;
import com.oliveconnect.notification.service.NotificationService;
import com.oliveconnect.utilisateur.service.UtilisateurService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final UtilisateurService utilisateurService;

    public NotificationController(NotificationService notificationService, UtilisateurService utilisateurService) {
        this.notificationService = notificationService;
        this.utilisateurService = utilisateurService;
    }

    @GetMapping
    public List<NotificationResponse> mesNotifications(Authentication authentication) {
        String userId = utilisateurService.findByEmail(authentication.getName()).getId();
        return notificationService.findByDestinataire(userId).stream().map(NotificationResponse::from).toList();
    }

    @GetMapping("/non-lues/count")
    public Map<String, Long> compterNonLues(Authentication authentication) {
        String userId = utilisateurService.findByEmail(authentication.getName()).getId();
        return Map.of("nonLues", notificationService.compterNonLues(userId));
    }

    /** Ouverture du panneau : marque toutes les notifications de l'utilisateur connecté comme lues. */
    @PatchMapping("/lues")
    public Map<String, Long> marquerToutesLues() {
        return Map.of("modifiees", notificationService.marquerToutesLues());
    }

    @PatchMapping("/{id}/lue")
    public NotificationResponse marquerLue(@PathVariable String id) {
        return NotificationResponse.from(notificationService.marquerLue(id));
    }
}
