package com.oliveconnect.ressource.service;

import com.oliveconnect.ressource.entity.Ressource;

/**
 * Disponibilité calculée d'une ressource pour un jour donné (jamais stockée, voir
 * StatutRessource). motif et tourneeId sont renseignés seulement si elle est indisponible ;
 * tourneeId seulement si c'est une tournée qui l'occupe ce jour-là.
 */
public record DisponibiliteRessource(Ressource ressource, boolean disponible, String motif, String tourneeId) {
}
