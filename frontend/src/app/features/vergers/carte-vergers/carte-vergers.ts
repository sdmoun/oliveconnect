import { AfterViewInit, Component, OnDestroy, signal } from '@angular/core';
import * as L from 'leaflet';
import {
  LABELS_STATUT_ALERTE,
  LABELS_STATUT_VERGER,
  LABELS_TYPE_ALERTE,
  StatutAlerte,
  StatutVerger,
} from '../../../core/models/enums';
import { AlerteVerger } from '../../../core/models/alerte.model';
import { VergerCartePublique } from '../../../core/models/verger.model';
import { AlerteService } from '../../../core/services/alerte.service';
import { AuthService } from '../../../core/services/auth.service';
import { VergerService } from '../../../core/services/verger.service';

/**
 * Palette validée (ΔE CVD/normal-vision, outil dataviz) pour 5 catégories
 * affichées simultanément sur la carte : jaune/aqua/bleu/violet/rouge, pas
 * la palette par défaut à 8 teintes (bleu+violet se confondent dès la 4e/5e
 * catégorie affichée ensemble).
 */
const COULEURS_STATUT: Record<StatutVerger, string> = {
  EN_ATTENTE: '#eda100',
  MATURITE_OPTIMALE: '#1baf7a',
  EN_COURS_RECOLTE: '#2a78d6',
  RECOLTE: '#4a3aa7',
  PROBLEME_SIGNALE: '#e34948',
};

const STATUTS_VERGER: StatutVerger[] = [
  'EN_ATTENTE',
  'MATURITE_OPTIMALE',
  'EN_COURS_RECOLTE',
  'RECOLTE',
  'PROBLEME_SIGNALE',
];

/** Alertes encore à traiter : une alerte TRAITEE ou IGNOREE n'a plus à apparaître sur la carte. */
const STATUTS_ALERTE_VISIBLES: StatutAlerte[] = ['NOUVELLE', 'EN_COURS_TRAITEMENT'];

const CENTRE_SFAX: L.LatLngExpression = [34.74, 10.76];

/**
 * Icône différente des marqueurs de verger (ronds colorés) pour distinguer une
 * alerte au premier coup d'œil. Stylée en ligne (pas de classe CSS du composant) :
 * Leaflet insère ce HTML directement dans le DOM de la carte, hors du rendu
 * Angular, donc l'encapsulation de vue du composant ne l'atteindrait pas.
 */
const ICONE_ALERTE = L.divIcon({
  className: 'icone-alerte',
  html:
    '<span style="display:flex;align-items:center;justify-content:center;width:26px;height:26px;' +
    'border-radius:50%;background:#e34948;color:#fff;font-size:15px;line-height:1;' +
    'box-shadow:0 0 0 2px #fff;">⚠</span>',
  iconSize: [26, 26],
  iconAnchor: [13, 13],
});

@Component({
  imports: [],
  selector: 'app-carte-vergers',
  styleUrl: './carte-vergers.scss',
  templateUrl: './carte-vergers.html',
})
export class CarteVergers implements AfterViewInit, OnDestroy {
  private carte: L.Map | undefined;
  private readonly couchesParStatut = new Map<StatutVerger, L.LayerGroup>();

  readonly statuts = STATUTS_VERGER;
  readonly labelsStatut = LABELS_STATUT_VERGER;
  readonly couleursStatut = COULEURS_STATUT;
  readonly statutsVisibles = signal<Record<StatutVerger, boolean>>(
    STATUTS_VERGER.reduce((acc, statut) => ({ ...acc, [statut]: true }), {} as Record<StatutVerger, boolean>),
  );

  /** Seuls responsable de collecte et administrateur voient les alertes sur la carte ; jamais le visiteur public. */
  readonly afficheAlertes: boolean;

  constructor(
    private readonly vergerService: VergerService,
    private readonly alerteService: AlerteService,
    private readonly authService: AuthService,
  ) {
    this.afficheAlertes = this.authService.hasAnyRole(['RESPONSABLE_COLLECTE', 'ADMINISTRATEUR']);
  }

  ngAfterViewInit(): void {
    this.carte = L.map('carte-vergers').setView(CENTRE_SFAX, 10);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '© OpenStreetMap',
      maxZoom: 18,
    }).addTo(this.carte);

    for (const statut of this.statuts) {
      this.couchesParStatut.set(statut, L.layerGroup().addTo(this.carte));
    }

    this.vergerService.cartePublique().subscribe((vergers) => this.afficherVergers(vergers));

    if (this.afficheAlertes) {
      const coucheAlertes = L.layerGroup().addTo(this.carte);
      this.alerteService.findAll().subscribe((alertes) => this.afficherAlertes(alertes, coucheAlertes));
    }
  }

  ngOnDestroy(): void {
    this.carte?.remove();
  }

  basculerStatut(statut: StatutVerger): void {
    const visibles = { ...this.statutsVisibles(), [statut]: !this.statutsVisibles()[statut] };
    this.statutsVisibles.set(visibles);

    const couche = this.couchesParStatut.get(statut);
    if (!couche || !this.carte) {
      return;
    }
    if (visibles[statut]) {
      couche.addTo(this.carte);
    } else {
      this.carte.removeLayer(couche);
    }
  }

  private afficherVergers(vergers: VergerCartePublique[]): void {
    for (const verger of vergers) {
      const couche = this.couchesParStatut.get(verger.statut);
      if (!couche) {
        continue;
      }
      const couleur = this.couleursStatut[verger.statut];
      const dateDerniereMesure = verger.dateDerniereMesureMaturite
        ? formatDateSansSecondes(verger.dateDerniereMesureMaturite)
        : 'aucune mesure disponible';
      L.circleMarker([verger.localisation.latitude, verger.localisation.longitude], {
        radius: 9,
        color: couleur,
        fillColor: couleur,
        fillOpacity: 0.85,
      })
        .bindPopup(
          `<strong>${verger.nom}</strong><br/>` +
            `${this.labelsStatut[verger.statut]}<br/>` +
            `Maturité: ${Math.round(verger.niveauMaturite * 100)}% (dernière mesure: ${dateDerniereMesure})<br/>` +
            `Variétés: ${verger.varietes.length > 0 ? verger.varietes.join(', ') : 'non renseignées'}`,
        )
        .addTo(couche);
    }
  }

  private afficherAlertes(alertes: AlerteVerger[], coucheAlertes: L.LayerGroup): void {
    for (const alerte of alertes) {
      if (!STATUTS_ALERTE_VISIBLES.includes(alerte.statut)) {
        continue;
      }
      L.marker([alerte.geolocalisation.latitude, alerte.geolocalisation.longitude], { icon: ICONE_ALERTE })
        .bindPopup(
          `<strong>Alerte : ${LABELS_TYPE_ALERTE[alerte.type]}</strong><br/>` +
            `Verger : ${alerte.vergerNom ?? alerte.vergerId}<br/>` +
            `Statut : ${LABELS_STATUT_ALERTE[alerte.statut]}<br/>` +
            `Signalée le ${formatDateSansSecondes(alerte.dateSignalement)}<br/>` +
            `${alerte.description}`,
        )
        .addTo(coucheAlertes);
    }
  }
}

/** « 03/12/2026 19:00 » : jj/mm/aaaa hh:mm, sans les secondes. */
function formatDateSansSecondes(iso: string): string {
  const date = new Date(iso);
  const deuxChiffres = (valeur: number) => valeur.toString().padStart(2, '0');
  return (
    `${deuxChiffres(date.getDate())}/${deuxChiffres(date.getMonth() + 1)}/${date.getFullYear()} ` +
    `${deuxChiffres(date.getHours())}:${deuxChiffres(date.getMinutes())}`
  );
}
