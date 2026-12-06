import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ActivatedRoute } from '@angular/router';
import { LABELS_STATUT_VERGER } from '../../../core/models/enums';
import { DetailVerger } from '../../../core/models/donnee-externe.model';
import { DonneeExterneService } from '../../../core/services/donnee-externe.service';
import { VergerService } from '../../../core/services/verger.service';
import { ParcelleVerger, Verger } from '../../../core/models/verger.model';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

@Component({
  imports: [CommonModule, RouterLink],
  selector: 'app-detail-verger',
  styleUrl: './detail-verger.scss',
  templateUrl: './detail-verger.html',
})
export class DetailVergerComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly vergerService = inject(VergerService);
  private readonly donneeExterneService = inject(DonneeExterneService);

  readonly labelsStatut = LABELS_STATUT_VERGER;
  readonly verger = signal<Verger | null>(null);
  readonly parcelles = signal<ParcelleVerger[]>([]);
  readonly detail = signal<DetailVerger | null>(null);
  readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    const id = this.route.snapshot.paramMap.get('id');
    if (!id) {
      return;
    }
    this.vergerService.findById(id).subscribe({
      next: (v) => this.verger.set(v),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de charger le verger.')),
    });
    this.vergerService.parcelles(id).subscribe({
      next: (p) => this.parcelles.set(p),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de charger les parcelles.')),
    });
    this.donneeExterneService.detailVerger(id).subscribe({
      next: (d) => this.detail.set(d),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de charger les données météo/maturité.')),
    });
  }
}
