package com.oliveconnect.notification;

import com.oliveconnect.utilisateur.UtilisateurService;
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
    public List<Notification> mesNotifications(Authentication authentication) {
        String userId = utilisateurService.findByEmail(authentication.getName()).getId();
        return notificationService.findByDestinataire(userId);
    }

    @GetMapping("/non-lues/count")
    public Map<String, Long> compterNonLues(Authentication authentication) {
        String userId = utilisateurService.findByEmail(authentication.getName()).getId();
        return Map.of("nonLues", notificationService.compterNonLues(userId));
    }

    @PatchMapping("/{id}/lue")
    public Notification marquerLue(@PathVariable String id) {
        return notificationService.marquerLue(id);
    }
}
