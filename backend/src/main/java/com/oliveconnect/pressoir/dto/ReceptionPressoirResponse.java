package com.oliveconnect.pressoir.dto;

import com.oliveconnect.common.enums.QualiteOlive;
import com.oliveconnect.pressoir.entity.ReceptionPressoir;

import java.time.Instant;

public record ReceptionPressoirResponse(
        String id,
        String tourneeId,
        String pressoirId,
        String benneRessourceId,
        double poids,
        QualiteOlive qualite,
        Instant dateReception,
        String responsablePressoirId
) {
    public static ReceptionPressoirResponse from(ReceptionPressoir r) {
        return new ReceptionPressoirResponse(
                r.getId(), r.getTourneeId(), r.getPressoirId(), r.getBenneRessourceId(), r.getPoids(),
                r.getQualite(), r.getDateReception(), r.getResponsablePressoirId()
        );
    }
}
