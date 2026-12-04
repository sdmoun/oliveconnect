package com.oliveconnect.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ProductionSafetyConfig ne dépend que de trois String (jwt-secret, admin.email,
 * admin.mot-de-passe) : testée isolément via ApplicationContextRunner, sans démarrer
 * toute l'application (pas de Mongo requis). Chaque test part de valeurs valides par
 * défaut (validesParDefaut) et ne fait varier que la propriété sous test.
 */
class ProductionSafetyConfigTest {

    private static final String SECRET_VALIDE = "un-secret-de-production-suffisamment-long-genere-par-render";
    private static final String EMAIL_VALIDE = "admin@coopérative-reelle.tn";
    private static final String MOT_DE_PASSE_VALIDE = "mot-de-passe-de-production-solide";

    private final ApplicationContextRunner validesParDefaut = new ApplicationContextRunner()
            .withUserConfiguration(ProductionSafetyConfig.class)
            .withPropertyValues(
                    "spring.profiles.active=prod",
                    "oliveconnect.security.jwt-secret=" + SECRET_VALIDE,
                    "oliveconnect.admin.email=" + EMAIL_VALIDE,
                    "oliveconnect.admin.mot-de-passe=" + MOT_DE_PASSE_VALIDE
            );

    @Test
    void toutesValeursValides_demarreEnProduction() {
        validesParDefaut.run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void secretDeDeveloppementParDefaut_refuseDeDemarrerEnProduction() {
        validesParDefaut.withPropertyValues(
                "oliveconnect.security.jwt-secret=" + ProductionSafetyConfig.SECRET_DEV_PAR_DEFAUT
        ).run(context -> assertThat(context).hasFailed());
    }

    @Test
    void secretTropCourt_refuseDeDemarrerEnProduction() {
        validesParDefaut.withPropertyValues(
                "oliveconnect.security.jwt-secret=trop-court"
        ).run(context -> assertThat(context).hasFailed());
    }

    @Test
    void emailAdminDeDeveloppementParDefaut_refuseDeDemarrerEnProduction() {
        validesParDefaut.withPropertyValues(
                "oliveconnect.admin.email=" + ProductionSafetyConfig.ADMIN_EMAIL_DEV_PAR_DEFAUT
        ).run(context -> assertThat(context).hasFailed());
    }

    @Test
    void motDePasseAdminDeDeveloppementParDefaut_refuseDeDemarrerEnProduction() {
        validesParDefaut.withPropertyValues(
                "oliveconnect.admin.mot-de-passe=" + ProductionSafetyConfig.ADMIN_MOT_DE_PASSE_DEV_PAR_DEFAUT
        ).run(context -> assertThat(context).hasFailed());
    }

    @Test
    void motDePasseAdminVide_refuseDeDemarrerEnProduction() {
        validesParDefaut.withPropertyValues(
                "oliveconnect.admin.mot-de-passe="
        ).run(context -> assertThat(context).hasFailed());
    }

    @Test
    void motDePasseAdminTropCourt_refuseDeDemarrerEnProduction() {
        validesParDefaut.withPropertyValues(
                "oliveconnect.admin.mot-de-passe=court1234" // 9 caractères, minimum 12
        ).run(context -> assertThat(context).hasFailed());
    }

    @Test
    void valeursDeDeveloppement_accepteesHorsProfilProd() {
        new ApplicationContextRunner()
                .withUserConfiguration(ProductionSafetyConfig.class)
                .withPropertyValues(
                        "oliveconnect.security.jwt-secret=" + ProductionSafetyConfig.SECRET_DEV_PAR_DEFAUT,
                        "oliveconnect.admin.email=" + ProductionSafetyConfig.ADMIN_EMAIL_DEV_PAR_DEFAUT,
                        "oliveconnect.admin.mot-de-passe=" + ProductionSafetyConfig.ADMIN_MOT_DE_PASSE_DEV_PAR_DEFAUT
                )
                .run(context -> assertThat(context).hasNotFailed());
    }
}
