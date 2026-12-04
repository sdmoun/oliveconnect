import { AfterViewInit, Component, OnDestroy } from '@angular/core';
import * as L from 'leaflet';
import { LABELS_STATUT_VERGER, StatutVerger } from '../../../core/models/enums';
import { VergerCartePublique } from '../../../core/models/verger.model';
import { VergerService } from '../../../core/services/verger.service';

const COULEURS_STATUT: Record<StatutVerger, string> = {
  EN_ATTENTE: '#8a8f85',
  MATURITE_OPTIMALE: '#4b7a3d',
  EN_COURS_RECOLTE: '#2b6cb0',
  RECOLTE: '#6b4226',
  PROBLEME_SIGNALE: '#b3261e',
};

const CENTRE_SFAX: L.LatLngExpression = [34.74, 10.76];

@Component({
  imports: [],
  selector: 'app-carte-vergers',
  styleUrl: './carte-vergers.scss',
  templateUrl: './carte-vergers.html',
})
export class CarteVergers implements AfterViewInit, OnDestroy {
  private carte: L.Map | undefined;

  constructor(private readonly vergerService: VergerService) {}

  ngAfterViewInit(): void {
    this.carte = L.map('carte-vergers').setView(CENTRE_SFAX, 10);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '© OpenStreetMap',
      maxZoom: 18,
    }).addTo(this.carte);

    this.vergerService.cartePublique().subscribe((vergers) => {
      this.afficherVergers(vergers);
    });
  }

  ngOnDestroy(): void {
    this.carte?.remove();
  }

  private afficherVergers(vergers: VergerCartePublique[]): void {
    if (!this.carte) {
      return;
    }
    for (const verger of vergers) {
      const couleur = COULEURS_STATUT[verger.statut] ?? '#8a8f85';
      const dateDerniereMesure = verger.dateDerniereMesureMaturite
        ? new Date(verger.dateDerniereMesureMaturite).toLocaleString('fr-FR')
        : 'aucune mesure disponible';
      L.circleMarker([verger.localisation.latitude, verger.localisation.longitude], {
        radius: 9,
        color: couleur,
        fillColor: couleur,
        fillOpacity: 0.85,
      })
        .bindPopup(
          `<strong>${verger.nom}</strong><br/>` +
            `${LABELS_STATUT_VERGER[verger.statut]}<br/>` +
            `Maturité: ${Math.round(verger.niveauMaturite * 100)}% (dernière mesure: ${dateDerniereMesure})<br/>` +
            `Variétés: ${verger.varietes.length > 0 ? verger.varietes.join(', ') : 'non renseignées'}`,
        )
        .addTo(this.carte);
    }
  }
}
