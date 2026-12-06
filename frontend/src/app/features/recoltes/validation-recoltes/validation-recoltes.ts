import { Component, ElementRef, OnInit, inject, signal, viewChild } from '@angular/core';
import { DatePipe } from '@angular/common';
import { Router } from '@angular/router';
import { LABELS_TYPE_RECOLTE } from '../../../core/models/enums';
import { RecolteDetaillee } from '../../../core/models/recolte.model';
import { RecolteService } from '../../../core/services/recolte.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

@Component({
  imports: [DatePipe],
  selector: 'app-validation-recoltes',
  styleUrl: './validation-recoltes.scss',
  templateUrl: './validation-recoltes.html',
})
export class ValidationRecoltes implements OnInit {
  private readonly recolteService = inject(RecolteService);
  private readonly router = inject(Router);
  private readonly dialogue = viewChild.required<ElementRef<HTMLDialogElement>>('dialoguePlanifier');

  readonly labelsType = LABELS_TYPE_RECOLTE;
  readonly recoltes = signal<RecolteDetaillee[]>([]);
  readonly erreur = signal<string | null>(null);
  readonly enCours = signal<string | null>(null);
  /** Récolte qui vient d'être validée : la boîte de dialogue propose de la planifier. */
  readonly recolteValidee = signal<RecolteDetaillee | null>(null);

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.recolteService.findAll('DEMANDEE').subscribe((recoltes) => this.recoltes.set(recoltes));
  }

  valider(recolte: RecolteDetaillee): void {
    this.erreur.set(null);
    this.enCours.set(recolte.id);
    this.recolteService.valider(recolte.id).subscribe({
      next: () => {
        this.enCours.set(null);
        this.recoltes.update((liste) => liste.filter((r) => r.id !== recolte.id));
        this.recolteValidee.set(recolte);
        this.dialogue().nativeElement.showModal();
      },
      error: (err) => {
        this.enCours.set(null);
        this.erreur.set(messageErreurHttp(err, 'Impossible de valider cette récolte.'));
      },
    });
  }

  /** Ouvre l'écran de planification avec cette récolte cochée et sa date souhaitée proposée. */
  planifierMaintenant(): void {
    const recolte = this.recolteValidee();
    this.dialogue().nativeElement.close();
    if (recolte) {
      this.router.navigate(['/tournees/planifier'], { queryParams: { recolte: recolte.id } });
    }
  }

  plusTard(): void {
    this.dialogue().nativeElement.close();
  }

  surFermetureDialogue(): void {
    this.recolteValidee.set(null);
  }
}
