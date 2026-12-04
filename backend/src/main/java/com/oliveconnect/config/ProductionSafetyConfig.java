package com.oliveconnect.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Garde-fou activé uniquement par le profil "prod" (SPRING_PROFILES_ACTIVE=prod en
 * déploiement, cf. render.yaml) : un JWT_SECRET ou des identifiants administrateur
 * restés à leur valeur de développement, vides ou trop courts, ne doivent jamais
 * passer inaperçus en production — l'application refuse de démarrer plutôt que de
 * signer des jetons avec un secret connu/faible ou de créer un compte admin prévisible.
 *
 * @PostConstruct (pendant l'initialisation des beans, avant finishRefresh()) plutôt
 * qu'un CommandLineRunner : le serveur HTTP n'a donc pas encore commencé à accepter
 * de requêtes quand cette vérification échoue.
 */
@Configuration
@Profile("prod")
public class ProductionSafetyConfig {

    static final String SECRET_DEV_PAR_DEFAUT = "changeit-dev-secret-changeit-dev-secret-32";
    static final int LONGUEUR_MINIMALE_SECRET = 32;

    static final String ADMIN_EMAIL_DEV_PAR_DEFAUT = "admin@oliveconnect.tn";
    static final String ADMIN_MOT_DE_PASSE_DEV_PAR_DEFAUT = "AdminOlive2026!";
    static final int LONGUEUR_MINIMALE_MOT_DE_PASSE_ADMIN = 12;

    private final String jwtSecret;
    private final String adminEmail;
    private final String adminMotDePasse;

    public ProductionSafetyConfig(
            @Value("${oliveconnect.security.jwt-secret}") String jwtSecret,
            @Value("${oliveconnect.admin.email}") String adminEmail,
            @Value("${oliveconnect.admin.mot-de-passe}") String adminMotDePasse
    ) {
        this.jwtSecret = jwtSecret;
        this.adminEmail = adminEmail;
        this.adminMotDePasse = adminMotDePasse;
    }

    @PostConstruct
    void verifierConfigurationProduction() {
        verifierSecretJwt();
        verifierIdentifiantsAdmin();
    }

    private void verifierSecretJwt() {
        if (jwtSecret.equals(SECRET_DEV_PAR_DEFAUT)) {
            throw new IllegalStateException(
                    "JWT_SECRET est resté à sa valeur de développement par défaut : "
                            + "définir une variable d'environnement JWT_SECRET propre à la production.");
        }
        if (jwtSecret.length() < LONGUEUR_MINIMALE_SECRET) {
            throw new IllegalStateException(
                    "JWT_SECRET fait " + jwtSecret.length() + " caractères, minimum "
                            + LONGUEUR_MINIMALE_SECRET + " requis en production.");
        }
    }

    private void verifierIdentifiantsAdmin() {
        if (adminEmail.equals(ADMIN_EMAIL_DEV_PAR_DEFAUT)) {
            throw new IllegalStateException(
                    "OLIVECONNECT_ADMIN_EMAIL est resté à l'adresse de développement par défaut : "
                            + "définir une variable d'environnement OLIVECONNECT_ADMIN_EMAIL propre à la production.");
        }
        if (adminMotDePasse.isEmpty()) {
            throw new IllegalStateException(
                    "OLIVECONNECT_ADMIN_MOTDEPASSE est vide : définir une variable d'environnement "
                            + "OLIVECONNECT_ADMIN_MOTDEPASSE propre à la production.");
        }
        if (adminMotDePasse.equals(ADMIN_MOT_DE_PASSE_DEV_PAR_DEFAUT)) {
            throw new IllegalStateException(
                    "OLIVECONNECT_ADMIN_MOTDEPASSE est resté à sa valeur de développement par défaut : "
                            + "définir une variable d'environnement OLIVECONNECT_ADMIN_MOTDEPASSE propre à la production.");
        }
        if (adminMotDePasse.length() < LONGUEUR_MINIMALE_MOT_DE_PASSE_ADMIN) {
            throw new IllegalStateException(
                    "OLIVECONNECT_ADMIN_MOTDEPASSE fait " + adminMotDePasse.length() + " caractères, minimum "
                            + LONGUEUR_MINIMALE_MOT_DE_PASSE_ADMIN + " requis en production.");
        }
    }
}
