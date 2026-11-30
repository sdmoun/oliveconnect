package com.oliveconnect.ressource;

import com.oliveconnect.common.enums.StatutRessource;
import com.oliveconnect.common.enums.StatutTournee;
import com.oliveconnect.common.enums.TypeRessource;
import com.oliveconnect.common.util.FuseauMetier;
import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.ressource.repository.RessourceRepository;
import com.oliveconnect.ressource.service.RessourceService;
import com.oliveconnect.tournee.entity.AffectationRessource;
import com.oliveconnect.tournee.entity.Tournee;
import com.oliveconnect.tournee.repository.TourneeRepository;
import com.oliveconnect.tournee.service.TourneeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Une ressource est disponible pour une date si son statut physique est
 * DISPONIBLE et si aucune tournée PLANIFIEE/EN_COURS ce jour-là ne la mobilise
 * — la disponibilité n'est plus un statut global (bug corrigé : une ressource
 * affectée le 2/12 redevient disponible le 10/12).
 */
@SpringBootTest
@ActiveProfiles("test")
class RessourceDisponibiliteTest {

    private static final LocalDate DATE_OCCUPEE = LocalDate.of(2026, 12, 2);
    private static final LocalDate DATE_LIBRE = LocalDate.of(2026, 12, 10);

    @Autowired
    private RessourceService ressourceService;
    @Autowired
    private RessourceRepository ressourceRepository;
    @Autowired
    private TourneeRepository tourneeRepository;
    @Autowired
    private TourneeService tourneeService;

    @Test
    void ressourceAffecteeADate_indisponibleCeJourLa_disponibleUneAutreDate() {
        Ressource ressource = creerRessource(StatutRessource.DISPONIBLE);
        creerTournee(DATE_OCCUPEE, StatutTournee.PLANIFIEE, ressource.getId());

        assertFalse(ressourceService.estDisponible(ressource.getId(), DATE_OCCUPEE));
        assertTrue(ressourceService.estDisponible(ressource.getId(), DATE_LIBRE));
    }

    @Test
    void ressourceEnMaintenance_jamaisDisponible() {
        Ressource ressource = creerRessource(StatutRessource.MAINTENANCE);

        assertFalse(ressourceService.estDisponible(ressource.getId(), DATE_OCCUPEE));
        assertFalse(ressourceService.estDisponible(ressource.getId(), DATE_LIBRE));
    }

    @Test
    void tourneeAnnulee_ressourceRedevientDisponibleCeJourLa() {
        Ressource ressource = creerRessource(StatutRessource.DISPONIBLE);
        Tournee tournee = creerTournee(DATE_OCCUPEE, StatutTournee.PLANIFIEE, ressource.getId());
        assertFalse(ressourceService.estDisponible(ressource.getId(), DATE_OCCUPEE));

        tourneeService.annuler(tournee.getId());

        assertTrue(ressourceService.estDisponible(ressource.getId(), DATE_OCCUPEE));
    }

    private Ressource creerRessource(StatutRessource statut) {
        Ressource ressource = new Ressource();
        ressource.setType(TypeRessource.TRACTEUR);
        ressource.setLibelle("Tracteur test");
        ressource.setStatut(statut);
        return ressourceRepository.save(ressource);
    }

    private Tournee creerTournee(LocalDate date, StatutTournee statut, String ressourceId) {
        Tournee tournee = new Tournee();
        tournee.setDateTournee(date.atTime(8, 0).atZone(FuseauMetier.ZONE).toInstant());
        tournee.setResponsableCollecteId("responsable-1");
        tournee.setChefEquipeId("chef-1");
        tournee.setStatut(statut);
        tournee.getRessourcesAffectees().add(new AffectationRessource(ressourceId, TypeRessource.TRACTEUR, null, null));
        return tourneeRepository.save(tournee);
    }
}
