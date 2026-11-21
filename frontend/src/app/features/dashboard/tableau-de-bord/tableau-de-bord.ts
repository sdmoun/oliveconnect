import { Component, OnInit, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { StatistiqueAgregee } from '../../../core/models/statistique.model';
import { Verger } from '../../../core/models/verger.model';
import { StatistiqueService } from '../../../core/services/statistique.service';
import { VergerService } from '../../../core/services/verger.service';

const GLOBAL_PRESSOIRS = 'GLOBAL_PRESSOIRS';

@Component({
  imports: [CommonModule],
  selector: 'app-tableau-de-bord',
  styleUrl: './tableau-de-bord.scss',
  templateUrl: './tableau-de-bord.html',
})
export class TableauDeBord implements OnInit {
  private readonly statistiques = signal<StatistiqueAgregee[]>([]);
  private readonly vergers = signal<Verger[]>([]);

  readonly statistiquesVergers = computed(() =>
    this.statistiques().filter((s) => s.vergerId !== GLOBAL_PRESSOIRS),
  );

  readonly statistiqueGlobale = computed(() =>
    this.statistiques().find((s) => s.vergerId === GLOBAL_PRESSOIRS),
  );

  constructor(
    private readonly statistiqueService: StatistiqueService,
    private readonly vergerService: VergerService,
  ) {}

  ngOnInit(): void {
    this.statistiqueService.tableauDeBord().subscribe((s) => this.statistiques.set(s));
    this.vergerService.findAll().subscribe((v) => this.vergers.set(v));
  }

  nomVerger(vergerId: string): string {
    return this.vergers().find((v) => v.id === vergerId)?.nom ?? vergerId;
  }

  pourcentage(valeur: number | undefined, max: number): number {
    if (!valeur) {
      return 0;
    }
    return Math.min(100, Math.round((valeur / max) * 100));
  }
}
