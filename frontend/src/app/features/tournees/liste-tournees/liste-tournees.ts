import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { LABELS_STATUT_TOURNEE, StatutTournee } from '../../../core/models/enums';
import { TourneeDetail } from '../../../core/models/tournee.model';
import { AuthService } from '../../../core/services/auth.service';
import { TourneeService } from '../../../core/services/tournee.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

@Component({
  imports: [DatePipe, DecimalPipe, RouterLink],
  selector: 'app-liste-tournees',
  styleUrl: './liste-tournees.scss',
  templateUrl: './liste-tournees.html',
})
export class ListeTournees implements OnInit {
  private readonly authService = inject(AuthService);

  readonly tournees = signal<TourneeDetail[]>([]);
  readonly erreur = signal<string | null>(null);
  readonly statutFiltre = signal<StatutTournee | ''>('');
  readonly duFiltre = signal<string>('');
  readonly auFiltre = signal<string>('');

  readonly labelsStatut = LABELS_STATUT_TOURNEE;
  readonly statuts: StatutTournee[] = ['PLANIFIEE', 'EN_COURS', 'TERMINEE', 'ANNULEE'];

  /** Mêmes rôles que PUT et PATCH /annuler côté backend (@PreAuthorize). */
  readonly peutAnnuler = computed(() => this.authService.hasAnyRole(['RESPONSABLE_COLLECTE', 'ADMINISTRATEUR']));

  constructor(private readonly tourneeService: TourneeService) {}

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.erreur.set(null);
    this.tourneeService
      .findAll({
        statut: this.statutFiltre() || undefined,
        du: this.duFiltre() || undefined,
        au: this.auFiltre() || undefined,
      })
      .subscribe({
        next: (tournees) => this.tournees.set(tournees),
        error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de charger les tournées.')),
      });
  }

  surChangementStatut(event: Event): void {
    this.statutFiltre.set((event.target as HTMLSelectElement).value as StatutTournee | '');
    this.charger();
  }

  surChangementDu(event: Event): void {
    this.duFiltre.set((event.target as HTMLInputElement).value);
    this.charger();
  }

  surChangementAu(event: Event): void {
    this.auFiltre.set((event.target as HTMLInputElement).value);
    this.charger();
  }

  annuler(tournee: TourneeDetail): void {
    this.erreur.set(null);
    this.tourneeService.annuler(tournee.id).subscribe({
      next: () => this.charger(),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible d’annuler cette tournée.')),
    });
  }
}
