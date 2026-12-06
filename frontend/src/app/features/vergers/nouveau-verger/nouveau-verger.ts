import { Component, OnInit, inject, signal, viewChild } from '@angular/core';
import { Icone } from '../../../shared/icone/icone';
import { FormArray, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { GeoPoint } from '../../../core/models/geo.model';
import { VarieteOlive } from '../../../core/models/verger.model';
import { VarieteOliveService, VergerService } from '../../../core/services/verger.service';
import { CarteSelectionPosition } from '../../../shared/carte-selection-position/carte-selection-position';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

@Component({
  imports: [Icone, ReactiveFormsModule, CarteSelectionPosition],
  selector: 'app-nouveau-verger',
  styleUrl: './nouveau-verger.scss',
  templateUrl: './nouveau-verger.html',
})
export class NouveauVerger implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly carteSelection = viewChild(CarteSelectionPosition);

  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);
  readonly positionAcquise = signal(false);
  readonly varietes = signal<VarieteOlive[]>([]);
  readonly superficieVerger = signal(0);
  readonly sommeParcelles = signal(0);

  readonly form = this.fb.group({
    nom: ['', Validators.required],
    superficie: [1, [Validators.required, Validators.min(0.1)]],
    longitude: [null as number | null, Validators.required],
    latitude: [null as number | null, Validators.required],
    parcelles: this.fb.array([this.creerParcelle()]),
  });

  constructor(
    private readonly vergerService: VergerService,
    private readonly varieteOliveService: VarieteOliveService,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    this.varieteOliveService.findAll().subscribe((varietes) => this.varietes.set(varietes));
    this.recalculerSuperficies();
    this.form.valueChanges.subscribe(() => this.recalculerSuperficies());
  }

  private recalculerSuperficies(): void {
    this.superficieVerger.set(this.form.get('superficie')?.value ?? 0);
    const somme = this.parcelles.controls.reduce(
      (total, controle) => total + (controle.get('superficie')?.value ?? 0),
      0,
    );
    this.sommeParcelles.set(Math.round(somme * 100) / 100);
  }

  depassementSuperficie(): boolean {
    return this.sommeParcelles() > this.superficieVerger();
  }

  get parcelles(): FormArray {
    return this.form.get('parcelles') as FormArray;
  }

  private creerParcelle() {
    return this.fb.group({
      nom: ['', Validators.required],
      superficie: [0.5, [Validators.required, Validators.min(0.01)]],
      nombreArbres: [10, [Validators.required, Validators.min(1)]],
      varieteId: ['', Validators.required],
    });
  }

  ajouterParcelle(): void {
    this.parcelles.push(this.creerParcelle());
  }

  supprimerParcelle(index: number): void {
    if (this.parcelles.length > 1) {
      this.parcelles.removeAt(index);
    }
  }

  surPositionChoisie(point: GeoPoint): void {
    this.form.patchValue({ longitude: point.longitude, latitude: point.latitude });
    this.positionAcquise.set(true);
  }

  localiserAutomatiquement(): void {
    if (!navigator.geolocation) {
      this.erreur.set('La géolocalisation n’est pas disponible sur cet appareil.');
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (position) => {
        const point: GeoPoint = { longitude: position.coords.longitude, latitude: position.coords.latitude };
        this.form.patchValue({ longitude: point.longitude, latitude: point.latitude });
        this.positionAcquise.set(true);
        this.carteSelection()?.definirPosition(point);
      },
      () => this.erreur.set('Impossible de récupérer votre position.'),
    );
  }

  soumettre(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.erreur.set('Renseignez le nom, la superficie, la position et au moins une parcelle valide.');
      return;
    }
    if (this.depassementSuperficie()) {
      this.erreur.set(
        `La somme des parcelles (${this.sommeParcelles()} ha) dépasse la superficie du verger (${this.superficieVerger()} ha).`,
      );
      return;
    }
    this.erreur.set(null);
    this.enCours.set(true);
    const valeurs = this.form.getRawValue();
    this.vergerService
      .create({
        nom: valeurs.nom!,
        superficie: valeurs.superficie!,
        localisation: { longitude: valeurs.longitude!, latitude: valeurs.latitude! },
        parcelles: valeurs.parcelles!.map((parcelle) => ({
          nom: parcelle.nom!,
          superficie: parcelle.superficie!,
          nombreArbres: parcelle.nombreArbres!,
          niveauMaturite: 0,
          varieteId: parcelle.varieteId!,
        })),
      })
      .subscribe({
        next: () => {
          this.enCours.set(false);
          this.router.navigate(['/vergers']);
        },
        error: (err) => {
          this.enCours.set(false);
          this.erreur.set(messageErreurHttp(err, 'Impossible de créer le verger.'));
        },
      });
  }
}
