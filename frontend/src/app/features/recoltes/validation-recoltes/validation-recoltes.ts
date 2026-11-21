import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Recolte } from '../../../core/models/recolte.model';
import { RecolteService } from '../../../core/services/recolte.service';

@Component({
  imports: [CommonModule],
  selector: 'app-validation-recoltes',
  styleUrl: './validation-recoltes.scss',
  templateUrl: './validation-recoltes.html',
})
export class ValidationRecoltes implements OnInit {
  readonly recoltes = signal<Recolte[]>([]);

  constructor(private readonly recolteService: RecolteService) {}

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.recolteService.findAll('DEMANDEE').subscribe((recoltes) => this.recoltes.set(recoltes));
  }

  valider(recolte: Recolte): void {
    this.recolteService.valider(recolte.id).subscribe(() => this.charger());
  }
}
