package com.oliveconnect.verger.service;

import com.oliveconnect.common.enums.StatutVerger;
import com.oliveconnect.common.exception.AccessDeniedBusinessException;
import com.oliveconnect.common.exception.RequeteInvalideException;
import com.oliveconnect.common.exception.ResourceNotFoundException;
import com.oliveconnect.security.CurrentUser;
import com.oliveconnect.security.CurrentUserProvider;
import com.oliveconnect.verger.dto.CreateVergerRequest;
import com.oliveconnect.verger.dto.ResumeParcelles;
import com.oliveconnect.verger.entity.Parcelle;
import com.oliveconnect.verger.entity.Verger;
import com.oliveconnect.verger.repository.VergerRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

@Service
public class VergerService {

    private final VergerRepository vergerRepository;
    private final ParcelleService parcelleService;
    private final CurrentUserProvider currentUserProvider;
    private final double seuilMaturiteOptimale;

    public VergerService(VergerRepository vergerRepository, ParcelleService parcelleService,
                          CurrentUserProvider currentUserProvider,
                          @Value("${oliveconnect.maturite.seuil-optimal}") double seuilMaturiteOptimale) {
        this.vergerRepository = vergerRepository;
        this.parcelleService = parcelleService;
        this.currentUserProvider = currentUserProvider;
        this.seuilMaturiteOptimale = seuilMaturiteOptimale;
    }

    /** Pour un AGRICULTEUR, l'agriculteurId vient toujours du jeton ; pour les autres rôles, il est obligatoire dans la requête. */
    public Verger create(CreateVergerRequest request) {
        CurrentUser currentUser = currentUserProvider.get();
        String agriculteurId;
        if (currentUser.isAgriculteur()) {
            agriculteurId = currentUser.id();
        } else {
            if (request.agriculteurId() == null || request.agriculteurId().isBlank()) {
                throw new RequeteInvalideException("agriculteurId est obligatoire pour ce rôle");
            }
            agriculteurId = request.agriculteurId();
        }

        List<Parcelle> parcelles = parcelleService.preparer(request.parcelles());
        parcelleService.verifierSuperficie(request.superficie(), parcelles);

        Verger verger = new Verger();
        verger.setNom(request.nom());
        verger.setAgriculteurId(agriculteurId);
        verger.setLocalisation(request.localisation().toGeoJsonPoint());
        verger.setSuperficie(request.superficie());
        verger.setStatut(StatutVerger.EN_ATTENTE);
        verger.setDateCreation(Instant.now());
        Verger saved = vergerRepository.save(verger);

        // Deux écritures dans deux collections (prix de la référence, diapo 24 du cours :
        // « ce qui doit changer ensemble gagne à être imbriqué »). Pas de @Transactional :
        // l'embedded Mongo des tests n'est pas en replica set (même raisonnement que
        // TourneeService.demarrer). Toutes les règles sont vérifiées avant la première
        // écriture ; si l'écriture des parcelles échoue malgré tout, on compense en
        // supprimant le verger, pour ne jamais laisser un verger sans parcelle.
        try {
            parcelleService.enregistrer(saved.getId(), parcelles);
        } catch (RuntimeException e) {
            vergerRepository.deleteById(saved.getId());
            throw e;
        }
        return saved;
    }

    /** Parcelles d'un verger, avec le même contrôle de propriété que le verger lui-même. */
    public List<Parcelle> findParcellesVisibles(String vergerId) {
        Verger verger = findByIdVisible(vergerId);
        return parcelleService.findByVergerId(verger.getId());
    }

    /** Nombre de parcelles et variétés de chaque verger de la liste, en une seule agrégation (pas de N+1). */
    public Map<String, ResumeParcelles> resumerParcelles(Collection<Verger> vergers) {
        return parcelleService.resumerParVerger(vergers.stream().map(Verger::getId).toList());
    }

    public Verger findById(String id) {
        return vergerRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Verger", id));
    }

    /** Utilisé par les endpoints exposés : applique le contrôle de propriété pour un AGRICULTEUR. */
    public Verger findByIdVisible(String id) {
        Verger verger = findById(id);
        verifierProprietaireSiAgriculteur(verger);
        return verger;
    }

    public List<Verger> findAll() {
        return vergerRepository.findAll();
    }

    /** Requête groupée ($in) : utilisée pour enrichir une liste sans un appel par élément (pas de N+1). */
    public List<Verger> findAllById(Collection<String> ids) {
        return StreamSupport.stream(vergerRepository.findAllById(ids).spliterator(), false).toList();
    }

    /** Un AGRICULTEUR ne voit que ses propres vergers : le paramètre agriculteurId est ignoré pour lui. */
    public List<Verger> findAllVisibles(String agriculteurIdParam, StatutVerger statut) {
        CurrentUser currentUser = currentUserProvider.get();
        String agriculteurId = currentUser.isAgriculteur() ? currentUser.id() : agriculteurIdParam;

        if (agriculteurId != null && statut != null) {
            return vergerRepository.findByAgriculteurIdAndStatut(agriculteurId, statut);
        }
        if (agriculteurId != null) {
            return vergerRepository.findByAgriculteurId(agriculteurId);
        }
        if (statut != null) {
            return vergerRepository.findByStatut(statut);
        }
        return vergerRepository.findAll();
    }

    public List<Verger> findProche(double longitude, double latitude, double rayonKm) {
        Point point = new Point(longitude, latitude);
        Distance distance = new Distance(rayonKm, Metrics.KILOMETERS);
        return vergerRepository.findByLocalisationNear(point, distance);
    }

    public Verger updateStatut(String id, StatutVerger statut) {
        Verger verger = findById(id);
        verger.setStatut(statut);
        return vergerRepository.save(verger);
    }

    public Verger updateNiveauMaturite(String id, double niveauMaturite) {
        Verger verger = findById(id);
        verifierProprietaireSiAgriculteur(verger);
        return appliquerMesureMaturite(verger, niveauMaturite, Instant.now());
    }

    /**
     * Appelé par le job d'import des capteurs de maturité (donnée dynamique, III.2) :
     * pas de contrôle de propriété, car l'import n'a pas d'utilisateur agriculteur
     * connecté (exécution planifiée/au démarrage). dateMesure est la date du relevé
     * (pas forcément "maintenant"), reportée sur Verger.dateDerniereMesureMaturite.
     */
    public Verger appliquerMesureMaturite(String id, double niveauMaturite, Instant dateMesure) {
        return appliquerMesureMaturite(findById(id), niveauMaturite, dateMesure);
    }

    private Verger appliquerMesureMaturite(Verger verger, double niveauMaturite, Instant dateMesure) {
        verger.setNiveauMaturite(niveauMaturite);
        verger.setDateDerniereMesureMaturite(dateMesure);
        if (niveauMaturite >= seuilMaturiteOptimale && verger.getStatut() == StatutVerger.EN_ATTENTE) {
            verger.setStatut(StatutVerger.MATURITE_OPTIMALE);
        }
        return vergerRepository.save(verger);
    }

    private void verifierProprietaireSiAgriculteur(Verger verger) {
        CurrentUser currentUser = currentUserProvider.get();
        if (currentUser.isAgriculteur() && !verger.getAgriculteurId().equals(currentUser.id())) {
            throw new AccessDeniedBusinessException("Ce verger n'appartient pas à l'utilisateur courant");
        }
    }
}
