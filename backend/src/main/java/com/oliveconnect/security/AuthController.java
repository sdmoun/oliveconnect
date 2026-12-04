package com.oliveconnect.security;

import com.oliveconnect.common.enums.RoleUtilisateur;
import com.oliveconnect.security.dto.AuthResponse;
import com.oliveconnect.security.dto.LoginRequest;
import com.oliveconnect.security.dto.RegisterAgriculteurRequest;
import com.oliveconnect.utilisateur.entity.Utilisateur;
import com.oliveconnect.utilisateur.service.UtilisateurService;
import com.oliveconnect.utilisateur.dto.CreateUtilisateurRequest;
import com.oliveconnect.utilisateur.dto.UtilisateurResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UtilisateurService utilisateurService;
    private final JwtService jwtService;

    public AuthController(AuthenticationManager authenticationManager,
                           UtilisateurService utilisateurService,
                           JwtService jwtService) {
        this.authenticationManager = authenticationManager;
        this.utilisateurService = utilisateurService;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email(), request.motDePasse())
        );
        Utilisateur utilisateur = utilisateurService.findByEmail(request.email());
        String token = jwtService.generateToken(new CustomUserDetails(utilisateur));
        return AuthResponse.of(token, utilisateur);
    }

    /**
     * Le compte créé est en attente de validation par un administrateur (voir
     * UtilisateurService.create) : pas de jeton émis, le frontend ne doit pas
     * connecter l'utilisateur mais l'inviter à attendre la validation.
     */
    @PostMapping("/inscription")
    public ResponseEntity<UtilisateurResponse> inscription(@Valid @RequestBody RegisterAgriculteurRequest request) {
        CreateUtilisateurRequest createRequest = new CreateUtilisateurRequest(
                request.nom(), request.prenom(), request.email(), request.motDePasse(),
                request.telephone(), RoleUtilisateur.AGRICULTEUR, request.cin(), request.adresse(), null
        );
        Utilisateur created = utilisateurService.create(createRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(UtilisateurResponse.from(created));
    }
}
