import { AfterViewInit, Component, OnDestroy, output, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import * as L from 'leaflet';
import { GeoPoint } from '../../core/models/geo.model';

const CENTRE_SFAX: L.LatLngExpression = [34.74, 10.76];
let compteurInstances = 0;

/**
 * Carte Leaflet cliquable pour choisir une position (verger ou alerte) :
 * clic ou glisser-déposer du marqueur déplacent le point, `definirPosition()`
 * permet au parent de refléter une position obtenue par géolocalisation.
 */
@Component({
  selector: 'app-carte-selection-position',
  imports: [DecimalPipe],
  templateUrl: './carte-selection-position.html',
  styleUrl: './carte-selection-position.scss',
})
export class CarteSelectionPosition implements AfterViewInit, OnDestroy {
  readonly id = `carte-selection-position-${compteurInstances++}`;
  readonly positionChoisie = output<GeoPoint>();
  readonly coordonneesActuelles = signal<GeoPoint | null>(null);

  private carte?: L.Map;
  private marqueur?: L.Marker;

  ngAfterViewInit(): void {
    this.carte = L.map(this.id).setView(CENTRE_SFAX, 11);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '© OpenStreetMap',
      maxZoom: 18,
    }).addTo(this.carte);

    this.carte.on('click', (evenement: L.LeafletMouseEvent) => {
      const point: GeoPoint = { latitude: evenement.latlng.lat, longitude: evenement.latlng.lng };
      this.placerMarqueur(point);
      this.positionChoisie.emit(point);
    });
  }

  ngOnDestroy(): void {
    this.carte?.remove();
  }

  /** Appelé par le parent après une géolocalisation réussie, pour synchroniser la carte. */
  definirPosition(point: GeoPoint): void {
    this.placerMarqueur(point);
    this.carte?.setView([point.latitude, point.longitude], 13);
  }

  private placerMarqueur(point: GeoPoint): void {
    this.coordonneesActuelles.set(point);
    if (!this.carte) {
      return;
    }
    const latLng: L.LatLngExpression = [point.latitude, point.longitude];
    if (this.marqueur) {
      this.marqueur.setLatLng(latLng);
      return;
    }
    this.marqueur = L.marker(latLng, { draggable: true }).addTo(this.carte);
    this.marqueur.on('dragend', () => {
      const position = this.marqueur!.getLatLng();
      const nouveauPoint: GeoPoint = { latitude: position.lat, longitude: position.lng };
      this.coordonneesActuelles.set(nouveauPoint);
      this.positionChoisie.emit(nouveauPoint);
    });
  }
}
