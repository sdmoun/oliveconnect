package com.oliveconnect.pressoir.service;

import java.time.LocalDate;

/**
 * Une réception vient de faire franchir au pressoir le seuil de saturation du jour
 * (publié une seule fois : par la réception qui franchit le seuil). Les responsables de
 * collecte sont prévenus pour orienter les bennes suivantes ailleurs ou les reporter.
 */
public record PressoirPresquePleinEvent(String pressoirNom, LocalDate jour, double poidsRecu, double capacite) {
}
