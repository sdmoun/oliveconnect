package com.oliveconnect.verger.service;

import com.oliveconnect.common.exception.RequeteInvalideException;
import com.oliveconnect.variete.entity.VarieteOlive;
import com.oliveconnect.variete.service.VarieteOliveService;
import com.oliveconnect.verger.dto.ParcelleDto;
import com.oliveconnect.verger.dto.ResumeParcelles;
import com.oliveconnect.verger.entity.Parcelle;
import com.oliveconnect.verger.entity.VarieteSnapshot;
import com.oliveconnect.verger.repository.ParcelleRepository;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Parcelles d'un verger, stockées dans leur propre collection et reliées au
 * verger par {@code vergerId} (relation un-à-plusieurs, voir {@link Parcelle}).
 */
@Service
public class ParcelleService {

    private final ParcelleRepository parcelleRepository;
    private final VarieteOliveService varieteOliveService;
    private final MongoTemplate mongoTemplate;

    public ParcelleService(ParcelleRepository parcelleRepository, VarieteOliveService varieteOliveService,
                           MongoTemplate mongoTemplate) {
        this.parcelleRepository = parcelleRepository;
        this.varieteOliveService = varieteOliveService;
        this.mongoTemplate = mongoTemplate;
    }

    /**
     * Construit les parcelles (variété résolue en instantané dénormalisé, règle R4)
     * sans rien écrire : toutes les vérifications se font avant la première écriture
     * (voir VergerService.create).
     */
    public List<Parcelle> preparer(List<ParcelleDto> dtos) {
        return dtos.stream().map(this::toParcelle).toList();
    }

    /**
     * Une parcelle est un sous-ensemble physique du verger qui la contient
     * (règle métier) : la somme de leurs superficies ne peut donc pas dépasser
     * celle du verger. Non exprimable en $jsonSchema (qui ne voit qu'un document
     * à la fois), donc appliquée ici.
     */
    public void verifierSuperficie(double superficieVerger, List<Parcelle> parcelles) {
        double sommeParcelles = parcelles.stream().mapToDouble(Parcelle::getSuperficie).sum();
        if (sommeParcelles > superficieVerger) {
            throw new RequeteInvalideException(
                    "La somme des parcelles (" + formatHectares(sommeParcelles) + " ha) dépasse la superficie du verger ("
                            + formatHectares(superficieVerger) + " ha)");
        }
    }

    /** Une seule écriture (insertMany) pour toutes les parcelles du verger. */
    public List<Parcelle> enregistrer(String vergerId, List<Parcelle> parcelles) {
        parcelles.forEach(p -> p.setVergerId(vergerId));
        return parcelleRepository.saveAll(parcelles);
    }

    public List<Parcelle> findByVergerId(String vergerId) {
        return parcelleRepository.findByVergerIdOrderByNomAsc(vergerId);
    }

    /**
     * Nombre de parcelles et variétés distinctes, pour toute une liste de vergers
     * en UNE requête : $match {vergerId: {$in: [...]}} (servi par l'index
     * {vergerId: 1}) puis $group par vergerId — jamais une requête par verger
     * (pas de N+1). Un verger sans parcelle reçoit {@link ResumeParcelles#VIDE}.
     */
    public Map<String, ResumeParcelles> resumerParVerger(Collection<String> vergerIds) {
        Map<String, ResumeParcelles> resumes = new HashMap<>();
        vergerIds.forEach(id -> resumes.put(id, ResumeParcelles.VIDE));
        if (vergerIds.isEmpty()) {
            return resumes;
        }

        Aggregation pipeline = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("vergerId").in(vergerIds)),
                Aggregation.group("vergerId")
                        .count().as("nombre")
                        .addToSet("variete.nom").as("varietes")
        );
        for (Document resultat : mongoTemplate.aggregate(pipeline, "parcelles", Document.class).getMappedResults()) {
            List<String> varietes = resultat.getList("varietes", String.class, List.of()).stream()
                    .filter(Objects::nonNull)
                    .sorted()
                    .toList();
            long nombre = ((Number) resultat.get("nombre")).longValue();
            resumes.put(resultat.getString("_id"), new ResumeParcelles(nombre, varietes));
        }
        return resumes;
    }

    private Parcelle toParcelle(ParcelleDto dto) {
        Parcelle parcelle = new Parcelle();
        parcelle.setNom(dto.nom());
        parcelle.setSuperficie(dto.superficie());
        parcelle.setNombreArbres(dto.nombreArbres());
        parcelle.setNiveauMaturite(dto.niveauMaturite());
        if (dto.varieteId() != null) {
            VarieteOlive variete = varieteOliveService.findById(dto.varieteId());
            parcelle.setVariete(new VarieteSnapshot(variete.getId(), variete.getNom()));
        }
        return parcelle;
    }

    private String formatHectares(double valeur) {
        BigDecimal arrondi = BigDecimal.valueOf(valeur).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros();
        return arrondi.scale() < 0 ? arrondi.setScale(0).toPlainString() : arrondi.toPlainString();
    }
}
