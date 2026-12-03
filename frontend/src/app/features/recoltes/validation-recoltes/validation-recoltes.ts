import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RecolteDetaillee } from '../../../core/models/recolte.model';
import { RecolteService } from '../../../core/services/recolte.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

@Component({
  imports: [CommonModule],
  selector: 'app-validation-recoltes',
  styleUrl: './validation-recoltes.scss',
  templateUrl: './validation-recoltes.html',
})
export class ValidationRecoltes implements OnInit {
  readonly recoltes = signal<RecolteDetaillee[]>([]);
  readonly erreur = signal<string | null>(null);

  constructor(private readonly recolteService: RecolteService) {}

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.recolteService.findAll('DEMANDEE').subscribe((recoltes) => this.recoltes.set(recoltes));
  }

  valider(recolte: RecolteDetaillee): void {
    this.erreur.set(null);
    this.recolteService.valider(recolte.id).subscribe({
      next: () => this.charger(),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de valider cette récolte.')),
    });
  }
}
