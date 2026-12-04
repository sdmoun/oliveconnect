package com.oliveconnect.common.exception;

import com.oliveconnect.security.CompteEnAttenteException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.of(404, "NOT_FOUND", ex.getMessage()));
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ErrorResponse> handleBusinessRule(BusinessRuleException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorResponse.of(409, "BUSINESS_RULE_VIOLATION", ex.getMessage()));
    }

    @ExceptionHandler(AccessDeniedBusinessException.class)
    public ResponseEntity<ErrorResponse> handleAccessDeniedBusiness(AccessDeniedBusinessException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorResponse.of(403, "FORBIDDEN", ex.getMessage()));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentials(BadCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ErrorResponse.of(401, "UNAUTHORIZED", "Email ou mot de passe incorrect"));
    }

    /**
     * Plus spécifique que DisabledException ci-dessous : Spring choisit le
     * handler le plus précis, celui-ci prend donc le dessus pour un compte
     * EN_ATTENTE (voir StatutCompteUserDetailsChecker). Comme pour
     * DisabledException, n'est atteint qu'après vérification du mot de passe
     * (anti-énumération : un mot de passe faux ne doit jamais révéler le
     * statut du compte avant d'avoir prouvé qu'on le connaît).
     */
    @ExceptionHandler(CompteEnAttenteException.class)
    public ResponseEntity<ErrorResponse> handleCompteEnAttente(CompteEnAttenteException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ErrorResponse.of(401, "COMPTE_EN_ATTENTE", ex.getMessage()));
    }

    /**
     * Ne doit être atteint qu'après vérification du mot de passe (voir
     * SecurityConfig.authenticationProvider : le contrôle "actif" est déplacé
     * en post-authentication-check) — sinon un mot de passe faux sur un compte
     * désactivé révélerait l'existence et le statut du compte avant même
     * d'avoir prouvé qu'on le connaît.
     */
    @ExceptionHandler(DisabledException.class)
    public ResponseEntity<ErrorResponse> handleDisabled(DisabledException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ErrorResponse.of(401, "COMPTE_DESACTIVE", "Compte désactivé"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorResponse.of(403, "FORBIDDEN", "Accès refusé pour ce profil"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        List<String> details = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .toList();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(400, "VALIDATION_ERROR", "Requête invalide", details));
    }

    @ExceptionHandler(RequeteInvalideException.class)
    public ResponseEntity<ErrorResponse> handleRequeteInvalide(RequeteInvalideException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(400, "REQUETE_INVALIDE", ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(Exception ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.of(500, "INTERNAL_ERROR", "Erreur interne: " + ex.getMessage()));
    }
}
