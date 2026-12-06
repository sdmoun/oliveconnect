package com.oliveconnect.ressource.service;

import com.oliveconnect.ressource.entity.Ressource;
import com.oliveconnect.tournee.entity.Tournee;

import java.util.List;

/** Ressource après changement de statut, et tournées à venir qui la mobilisent encore. */
public record ChangementStatut(Ressource ressource, List<Tournee> tourneesImpactees) {
}
