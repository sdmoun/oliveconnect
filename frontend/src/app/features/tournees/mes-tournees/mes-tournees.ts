import { Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormBuilder, FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { LABELS_STATUT_TOURNEE, LABELS_STATUT_VERGER, StatutVerger } from '../../../core/models/enums';
import { GeoPoint } from '../../../core/models/geo.model';
import { QuantiteRecolteeRequest, RecolteDetail, TourneeDetail } from '../../../core/models/tournee.model';
import { ToastService } from '../../../core/services/toast.service';
import { TourneeService } from '../../../core/services/tournee.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';
import { Icone } from '../../../shared/icone/icone';

/** Saisie de terrain d'une tournée EN_COURS : avancement (%) et une quantité par récolte. */
type SaisieTournee = FormGroup<{
  avancement: FormControl<number>;
  quantites: FormGroup<Record<string, FormControl<number | null>>>;
}>;

/**
 * Statuts qu'un chef peut constater sur le terrain — même liste que le backend
 * (TourneeService.STATUTS_VERGER_TERRAIN) ; « Récolté » est posé à la clôture.
 */
const STATUTS_TERRAIN: StatutVerger[] = ['EN_COURS_RECOLTE', 'PROBLEME_SIGNALE'];

@Component({
  imports: [DatePipe, DecimalPipe, ReactiveFormsModule, Icone],
  selector: 'app-mes-tournees',
  styleUrl: './mes-tournees.scss',
  templateUrl: './mes-tournees.html',
})
export class MesTournees implements OnInit {
  private readonly fb = inject(FormBuilder).nonNullable;
  private readonly tourneeService = inject(TourneeService);
  private readonly toastService = inject(ToastService);

  readonly labelsStatut = LABELS_STATUT_TOURNEE;
  readonly labelsStatutVerger = LABELS_STATUT_VERGER;
  readonly statutsTerrain = STATUTS_TERRAIN;

  readonly tournees = signal<TourneeDetail[]>([]);
  readonly chargement = signal(true);
  readonly erreur = signal<string | null>(null);
  readonly envoiEnCours = signal<string | null>(null);

  /** Une tournée est EN_COURS à la fois en général ; triées pour le terrain : en cours, à venir, clôturées. */
  readonly enCours = computed(() => this.tournees().filter((t) => t.statut === 'EN_COURS'));
  readonly aVenir = computed(() =>
    this.tournees()
      .filter((t) => t.statut === 'PLANIFIEE')
      .sort((a, b) => a.dateTournee.localeCompare(b.dateTournee)),
  );
  readonly cloturees = computed(() =>
    this.tournees()
      .filter((t) => t.statut === 'TERMINEE')
      .sort((a, b) => (b.dateFin ?? b.dateTournee).localeCompare(a.dateFin ?? a.dateTournee)),
  );

  /** Formulaire de saisie par tournée EN_COURS, pré-rempli avec ce qui a déjà été enregistré. */
  private readonly saisies = new Map<string, SaisieTournee>();

  // --- Confirmation de clôture -------------------------------------------------------
  private readonly dialogueCloture = viewChild.required<ElementRef<HTMLDialogElement>>('dialogueCloture');
  readonly tourneeACloturer = signal<TourneeDetail | null>(null);

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.tourneeService.mesTournees().subscribe({
      next: (tournees) => {
        this.saisies.clear();
        for (const tournee of tournees.filter((t) => t.statut === 'EN_COURS')) {
          this.saisies.set(tournee.id, this.creerSaisie(tournee));
        }
        this.tournees.set(tournees);
        this.chargement.set(false);
      },
      error: (err) => {
        this.chargement.set(false);
        this.erreur.set(messageErreurHttp(err, 'Impossible de charger vos tournées.'));
      },
    });
  }

  private creerSaisie(tournee: TourneeDetail): SaisieTournee {
    const quantites: Record<string, FormControl<number | null>> = {};
    for (const recolte of tournee.recoltes) {
      quantites[recolte.id] = new FormControl<number | null>(recolte.quantiteRecoltee, [Validators.min(0.01)]);
    }
    return this.fb.group({
      avancement: this.fb.control(Math.round(tournee.avancement * 100), [
        Validators.required,
        Validators.min(0),
        Validators.max(100),
      ]),
      quantites: new FormGroup(quantites),
    });
  }

  saisie(tourneeId: string): SaisieTournee {
    return this.saisies.get(tourneeId)!;
  }

  quantite(tourneeId: string, recolteId: string): FormControl<number | null> {
    return this.saisie(tourneeId).controls.quantites.controls[recolteId];
  }

  /** Total saisi à l'écran (pas encore forcément enregistré). */
  totalSaisi(tournee: TourneeDetail): number {
    return this.quantitesSaisies(tournee.id).reduce((total, q) => total + q.quantiteRecoltee, 0);
  }

  totalEstime(tournee: TourneeDetail): number {
    return tournee.recoltes.reduce((total, r) => total + r.quantiteEstimee, 0);
  }

  /** Écart à l'estimation de l'agriculteur, en % (null tant que rien n'est saisi). */
  ecart(tourneeId: string, recolte: RecolteDetail): number | null {
    const valeur = this.quantite(tourneeId, recolte.id).value;
    if (valeur == null || valeur <= 0 || recolte.quantiteEstimee <= 0) return null;
    return (valeur - recolte.quantiteEstimee) / recolte.quantiteEstimee;
  }

  lienCarte(point: GeoPoint): string {
    return `https://www.google.com/maps?q=${point.latitude},${point.longitude}`;
  }

  /**
   * Même règle que TourneeService.verifierDateAtteinte côté backend (seule vraie
   * protection) : comparaison par jour calendaire au fuseau Africa/Tunis.
   */
  private jourTunis(date: Date): string {
    return new Intl.DateTimeFormat('en-CA', { timeZone: 'Africa/Tunis' }).format(date);
  }

  estPrevuDansLeFutur(tournee: TourneeDetail): boolean {
    return this.jourTunis(new Date(tournee.dateTournee)) > this.jourTunis(new Date());
  }

  // --- Actions -----------------------------------------------------------------------

  demarrer(tournee: TourneeDetail): void {
    this.erreur.set(null);
    this.envoiEnCours.set(tournee.id);
    this.tourneeService.demarrer(tournee.id).subscribe({
      next: () => {
        this.envoiEnCours.set(null);
        this.toastService.afficher('Tournée démarrée : les agriculteurs sont prévenus de votre arrivée.');
        this.charger();
      },
      error: (err) => this.echec(err, 'Impossible de démarrer cette tournée.'),
    });
  }

  enregistrer(tournee: TourneeDetail): void {
    const saisie = this.saisie(tournee.id);
    if (saisie.invalid) {
      saisie.markAllAsTouched();
      this.erreur.set('Vérifiez la saisie : avancement de 0 à 100 %, quantités positives.');
      return;
    }
    this.erreur.set(null);
    this.envoiEnCours.set(tournee.id);
    const quantites = this.quantitesSaisies(tournee.id);
    this.tourneeService
      .mettreAJourAvancement(tournee.id, {
        avancement: saisie.controls.avancement.value / 100,
        quantites: quantites.length > 0 ? quantites : undefined,
      })
      .subscribe({
        next: () => {
          this.envoiEnCours.set(null);
          this.toastService.afficher(`Avancement enregistré : ${saisie.controls.avancement.value} %.`);
          this.charger();
        },
        error: (err) => this.echec(err, 'Impossible d’enregistrer l’avancement.'),
      });
  }

  // --- Problème sur un verger : le motif est demandé, il part dans les notifications ---
  private readonly dialogueProbleme = viewChild.required<ElementRef<HTMLDialogElement>>('dialogueProbleme');
  readonly problemeEnCours = signal<{ tournee: TourneeDetail; recolte: RecolteDetail } | null>(null);
  readonly motifsRapides = ['Pluie', 'Accès au verger impossible', 'Panne de matériel', 'Agriculteur absent'];
  readonly motif = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(200)] });

  changerStatutVerger(tournee: TourneeDetail, recolte: RecolteDetail, statut: StatutVerger): void {
    if (!recolte.vergerId || recolte.vergerStatut === statut) return;
    if (statut === 'PROBLEME_SIGNALE') {
      this.motif.reset('');
      this.problemeEnCours.set({ tournee, recolte });
      this.dialogueProbleme().nativeElement.showModal();
      return;
    }
    this.envoyerStatut(tournee, recolte, statut);
  }

  choisirMotif(motif: string): void {
    this.motif.setValue(motif);
  }

  fermerProbleme(): void {
    this.dialogueProbleme().nativeElement.close();
  }

  confirmerProbleme(): void {
    const enCours = this.problemeEnCours();
    if (!enCours) return;
    if (this.motif.invalid || !this.motif.value.trim()) {
      this.motif.markAsTouched();
      return;
    }
    this.dialogueProbleme().nativeElement.close();
    this.envoyerStatut(enCours.tournee, enCours.recolte, 'PROBLEME_SIGNALE', this.motif.value.trim());
  }

  private envoyerStatut(tournee: TourneeDetail, recolte: RecolteDetail, statut: StatutVerger, motif?: string): void {
    this.erreur.set(null);
    this.tourneeService.mettreAJourStatutVerger(tournee.id, recolte.vergerId!, statut, motif).subscribe({
      next: (nouveau) => {
        // Mise à jour locale : un même verger peut figurer sur plusieurs récoltes de la tournée.
        this.tournees.update((liste) =>
          liste.map((t) =>
            t.id !== tournee.id
              ? t
              : {
                  ...t,
                  recoltes: t.recoltes.map((r) => (r.vergerId === recolte.vergerId ? { ...r, vergerStatut: nouveau } : r)),
                },
          ),
        );
        this.toastService.afficher(
          nouveau === 'PROBLEME_SIGNALE'
            ? `Problème signalé sur ${recolte.vergerNom} : la coopérative et l’agriculteur sont prévenus.`
            : `${recolte.vergerNom} : ${this.labelsStatutVerger[nouveau].toLowerCase()}.`,
        );
      },
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de changer le statut du verger.')),
    });
  }

  /** Avant d'ouvrir la confirmation : chaque récolte doit avoir sa quantité. */
  demanderCloture(tournee: TourneeDetail): void {
    const quantites = this.saisie(tournee.id).controls.quantites;
    const manquantes = tournee.recoltes.filter((r) => {
      const valeur = quantites.controls[r.id].value;
      return valeur == null || valeur <= 0;
    });
    if (manquantes.length > 0) {
      Object.values(quantites.controls).forEach((c) => c.markAsTouched());
      this.erreur.set(
        `Indiquez la quantité récoltée de chaque verger avant de clôturer (manquant : ${manquantes
          .map((r) => r.vergerNom)
          .join(', ')}).`,
      );
      return;
    }
    this.erreur.set(null);
    this.tourneeACloturer.set(tournee);
    this.dialogueCloture().nativeElement.showModal();
  }

  annulerCloture(): void {
    this.dialogueCloture().nativeElement.close();
  }

  surFermetureDialogue(): void {
    if (!this.envoiEnCours()) {
      this.tourneeACloturer.set(null);
    }
  }

  confirmerCloture(): void {
    const tournee = this.tourneeACloturer();
    if (!tournee) return;
    this.envoiEnCours.set(tournee.id);
    this.tourneeService.terminer(tournee.id, { quantites: this.quantitesSaisies(tournee.id) }).subscribe({
      next: () => {
        this.envoiEnCours.set(null);
        this.dialogueCloture().nativeElement.close();
        this.tourneeACloturer.set(null);
        this.toastService.afficher('Tournée clôturée. Les agriculteurs ont reçu les quantités récoltées.');
        this.charger();
      },
      error: (err) => {
        this.dialogueCloture().nativeElement.close();
        this.echec(err, 'Impossible de clôturer cette tournée.');
      },
    });
  }

  quantitesSaisies(tourneeId: string): QuantiteRecolteeRequest[] {
    const groupe = this.saisies.get(tourneeId)?.controls.quantites;
    if (!groupe) return [];
    return Object.entries(groupe.getRawValue())
      .filter(([, valeur]) => valeur != null && valeur > 0)
      .map(([recolteId, valeur]) => ({ recolteId, quantiteRecoltee: valeur as number }));
  }

  nomVerger(tournee: TourneeDetail, recolteId: string): string {
    return tournee.recoltes.find((r) => r.id === recolteId)?.vergerNom ?? '—';
  }

  private echec(err: unknown, message: string): void {
    this.envoiEnCours.set(null);
    this.erreur.set(messageErreurHttp(err, message));
    // Une tournée a pu être clôturée ailleurs entre-temps : on recharge l'état réel.
    this.charger();
  }
}
