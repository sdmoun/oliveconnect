import { Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import {
  DESCRIPTIONS_STATUT_RECOLTE,
  LABELS_STATUT_RECOLTE,
  LABELS_TYPE_RECOLTE,
  StatutRecolte,
} from '../../../core/models/enums';
import { Recolte } from '../../../core/models/recolte.model';
import { RecolteService } from '../../../core/services/recolte.service';
import { VergerService } from '../../../core/services/verger.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

/** Mêmes statuts que RecolteService.verifierModifiable côté backend (refus 409 sinon). */
const ANNULABLES = new Set<StatutRecolte>(['DEMANDEE', 'VALIDEE', 'PLANIFIEE']);

@Component({
  imports: [CommonModule, RouterLink],
  selector: 'app-mes-recoltes',
  styleUrl: './mes-recoltes.scss',
  templateUrl: './mes-recoltes.html',
})
export class MesRecoltes implements OnInit {
  private readonly recolteService = inject(RecolteService);
  private readonly vergerService = inject(VergerService);

  readonly labelsStatut = LABELS_STATUT_RECOLTE;
  readonly labelsType = LABELS_TYPE_RECOLTE;
  readonly descriptionsStatut = DESCRIPTIONS_STATUT_RECOLTE;

  readonly recoltes = signal<Recolte[]>([]);
  /** Nom de chaque verger de l'agriculteur, par id (GET /vergers ne renvoie que les siens). */
  private readonly nomsVergers = signal<Record<string, string>>({});
  readonly erreur = signal<string | null>(null);
  readonly message = signal<string | null>(null);

  /** Récolte dont la ligne « Détails » est dépliée (une seule à la fois). */
  readonly recolteDepliee = signal<string | null>(null);

  /** Récolte en attente de confirmation dans la boîte de dialogue. */
  readonly recolteAAnnuler = signal<Recolte | null>(null);
  readonly annulationEnCours = signal(false);
  private readonly dialogueAnnulation = viewChild.required<ElementRef<HTMLDialogElement>>('dialogueAnnulation');

  readonly nomVergerAAnnuler = computed(() => {
    const recolte = this.recolteAAnnuler();
    return recolte ? this.nomVerger(recolte) : '';
  });

  ngOnInit(): void {
    this.charger();
    this.vergerService.findAll().subscribe({
      next: (vergers) => this.nomsVergers.set(Object.fromEntries(vergers.map((v) => [v.id, v.nom]))),
      // Sans les noms, on affiche simplement l'identifiant du verger : pas bloquant.
      error: () => this.nomsVergers.set({}),
    });
  }

  charger(): void {
    this.recolteService.mesRecoltes().subscribe({
      next: (recoltes) => this.recoltes.set(recoltes),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de charger vos récoltes.')),
    });
  }

  nomVerger(recolte: Recolte): string {
    return this.nomsVergers()[recolte.vergerId] ?? recolte.vergerId;
  }

  estAnnulable(recolte: Recolte): boolean {
    return ANNULABLES.has(recolte.statut);
  }

  basculerDetails(recolte: Recolte): void {
    this.recolteDepliee.update((id) => (id === recolte.id ? null : recolte.id));
  }

  /** Étape 1 : ouvre la confirmation, n'annule rien. */
  demanderAnnulation(recolte: Recolte): void {
    this.erreur.set(null);
    this.message.set(null);
    this.recolteAAnnuler.set(recolte);
    this.dialogueAnnulation().nativeElement.showModal();
  }

  fermerDialogue(): void {
    this.dialogueAnnulation().nativeElement.close();
  }

  /** Appelé par l'événement close du <dialog> (bouton « Non », touche Échap ou après confirmation). */
  surFermetureDialogue(): void {
    if (!this.annulationEnCours()) {
      this.recolteAAnnuler.set(null);
    }
  }

  /** Étape 2 : l'agriculteur a confirmé, on appelle l'API. */
  confirmerAnnulation(): void {
    const recolte = this.recolteAAnnuler();
    if (!recolte) {
      return;
    }
    this.annulationEnCours.set(true);
    this.recolteService.annuler(recolte.id).subscribe({
      next: (annulee) => {
        // Mise à jour immédiate de la ligne avec la réponse du serveur (statut ANNULEE).
        this.recoltes.update((liste) => liste.map((r) => (r.id === annulee.id ? annulee : r)));
        this.message.set(`La récolte du verger « ${this.nomVerger(annulee)} » a été annulée.`);
        this.terminerAnnulation();
      },
      error: (err) => {
        this.erreur.set(messageErreurHttp(err, 'Impossible d’annuler cette récolte.'));
        this.terminerAnnulation();
        // Le statut a pu changer entre-temps (ex. tournée démarrée) : on recharge.
        this.charger();
      },
    });
  }

  private terminerAnnulation(): void {
    this.annulationEnCours.set(false);
    this.fermerDialogue();
    this.recolteAAnnuler.set(null);
  }
}
