import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { LABELS_STATUT_VERGER } from '../../../core/models/enums';
import { Verger } from '../../../core/models/verger.model';
import { AuthService } from '../../../core/services/auth.service';
import { VergerService } from '../../../core/services/verger.service';

@Component({
  imports: [CommonModule, RouterLink],
  selector: 'app-liste-vergers',
  styleUrl: './liste-vergers.scss',
  templateUrl: './liste-vergers.html',
})
export class ListeVergers implements OnInit {
  readonly vergers = signal<Verger[]>([]);
  readonly labelsStatut = LABELS_STATUT_VERGER;

  constructor(
    private readonly vergerService: VergerService,
    private readonly authService: AuthService,
  ) {}

  ngOnInit(): void {
    const utilisateur = this.authService.utilisateur();
    const filtres =
      utilisateur?.role === 'AGRICULTEUR' ? { agriculteurId: utilisateur.id } : undefined;
    this.vergerService.findAll(filtres).subscribe((vergers) => this.vergers.set(vergers));
  }
}
