import { Component, OnInit, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Icone } from '../../../shared/icone/icone';
import { StatistiqueAgregee } from '../../../core/models/statistique.model';
import { Verger } from '../../../core/models/verger.model';
import { StatistiqueService } from '../../../core/services/statistique.service';
import { VergerService } from '../../../core/services/verger.service';

const GLOBAL_PRESSOIRS = 'GLOBAL_PRESSOIRS';

@Component({
  imports: [CommonModule, Icone],
  selector: 'app-tableau-de-bord',
  styleUrl: './tableau-de-bord.scss',
  templateUrl: './tableau-de-bord.html',
})
export class TableauDeBord implements OnInit {
  private readonly statistiques = signal<StatistiqueAgregee[]>([]);
  private readonly vergers = signal<Verger[]>([]);

  /** Format "yyyy-MM", identique à celui attendu par l'API et par <input type="month">. */
  readonly periode = signal<string>(new Date().toISOString().slice(0, 7));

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
    this.charger();
    this.vergerService.findAll().subscribe((v) => this.vergers.set(v));
  }

  changerPeriode(periode: string): void {
    this.periode.set(periode);
    this.charger();
  }

  private charger(): void {
    this.statistiqueService.tableauDeBord(this.periode()).subscribe((s) => this.statistiques.set(s));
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
