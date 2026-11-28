package com.oliveconnect.variete.dto;

import com.oliveconnect.variete.entity.VarieteOlive;

public record VarieteOliveResponse(
        String id,
        String nom,
        String typeHuile,
        String periodeMaturiteTypique
) {
    public static VarieteOliveResponse from(VarieteOlive v) {
        return new VarieteOliveResponse(v.getId(), v.getNom(), v.getTypeHuile(), v.getPeriodeMaturiteTypique());
    }
}
