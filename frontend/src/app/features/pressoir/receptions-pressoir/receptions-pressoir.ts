import { Component, DestroyRef, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { DatePipe, DecimalPipe, formatDate } from '@angular/common';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { LABELS_QUALITE_OLIVE, LABELS_STATUT_TOURNEE, QualiteOlive } from '../../../core/models/enums';
import { CapaciteJour, Pressoir, ReceptionPressoir } from '../../../core/models/pressoir.model';
import { TourneeRecevable } from '../../../core/models/tournee.model';
import { AuthService } from '../../../core/services/auth.service';
import { PressoirService } from '../../../core/services/pressoir.service';
import { ToastService } from '../../../core/services/toast.service';
import { TourneeService } from '../../../core/services/tournee.service';
import { UtilisateurService } from '../../../core/services/utilisateur.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';
import { Icone } from '../../../shared/icone/icone';

/** Au-delà de ce taux d'occupation du jour, la jauge du pressoir passe en alerte. */
const SEUIL_SATURATION = 0.85;

function tauxOccupation(p: Pressoir): number {
  return p.capaciteDuJour > 0 ? Math.min(1, Math.max(0, p.poidsRecuDuJour / p.capaciteDuJour)) : 1;
}

/** Minuscules sans accents : « Pressoir Sfax Médina » est trouvé en tapant « medina ». */
function normaliser(texte: string): string {
  return texte.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase();
}

/** Jour (aaaa-mm-jj) d'une date au fuseau métier, comme les compteurs du serveur. */
function jourTunis(date: string): string {
  return formatDate(date, 'yyyy-MM-dd', 'fr-FR', '+0100');
}

@Component({
  imports: [DatePipe, DecimalPipe, ReactiveFormsModule, Icone],
  selector: 'app-receptions-pressoir',
  styleUrl: './receptions-pressoir.scss',
  templateUrl: './receptions-pressoir.html',
})
export class ReceptionsPressoir implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);
  private readonly pressoirService = inject(PressoirService);
  private readonly tourneeService = inject(TourneeService);
  private readonly utilisateurService = inject(UtilisateurService);
  private readonly toastService = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);

  readonly labelsQualite = LABELS_QUALITE_OLIVE;
  readonly labelsStatut = LABELS_STATUT_TOURNEE;
  readonly qualites: QualiteOlive[] = ['EXTRA', 'COURANTE', 'LAMPANTE'];

  readonly pressoirs = signal<Pressoir[]>([]);
  readonly tournees = signal<TourneeRecevable[]>([]);
  readonly receptions = signal<ReceptionPressoir[]>([]);
  readonly pressoirSelectionne = signal<string | null>(null);
  readonly erreur = signal<string | null>(null);
  readonly envoiEnCours = signal(false);

  readonly estResponsablePressoir = computed(() => this.authService.role() === 'RESPONSABLE_PRESSOIR');

  readonly form = this.fb.group({
    tourneeId: ['', Validators.required],
    // Désactivée tant qu'aucune tournée n'est choisie : ses bennes en dépendent.
    benneRessourceId: [{ value: '', disabled: true }, Validators.required],
    poids: [null as number | null, [Validators.required, Validators.min(1)]],
    qualite: ['EXTRA' as QualiteOlive, Validators.required],
  });

  private readonly tourneeIdChoisie = toSignal(this.form.controls.tourneeId.valueChanges, { initialValue: '' });

  readonly pressoir = computed(() => this.pressoirs().find((p) => p.id === this.pressoirSelectionne()) ?? null);

  /** Jauge : part de la capacité DU JOUR déjà occupée par les olives reçues aujourd'hui. */
  readonly occupation = computed(() => {
    const p = this.pressoir();
    return p ? tauxOccupation(p) : 0;
  });
  readonly sature = computed(() => this.occupation() >= SEUIL_SATURATION);

  // --- Recherche des pressoirs (administrateur : plusieurs pressoirs) ---------------
  readonly recherche = signal('');
  readonly seulementAvecPlace = signal(false);

  /** Filtre par nom (sans tenir compte des accents ni de la casse), puis tri : le plus de place libre d'abord. */
  readonly pressoirsFiltres = computed(() => {
    const terme = normaliser(this.recherche().trim());
    return this.pressoirs()
      .filter((p) => !terme || normaliser(p.nom).includes(terme))
      .filter((p) => !this.seulementAvecPlace() || p.capaciteRestanteDuJour > 0)
      .sort((a, b) => b.capaciteRestanteDuJour - a.capaciteRestanteDuJour);
  });

  readonly tauxOccupation = tauxOccupation;

  // --- Capacité de traitement communiquée --------------------------------------------
  readonly planningCapacite = signal<CapaciteJour[]>([]);
  readonly jourEdite = signal<CapaciteJour | null>(null);
  readonly envoiCapacite = signal(false);
  readonly motifsCapacite = ['Maintenance', 'Panne', 'Jour férié', 'Effectif réduit'];
  private readonly dialogueCapacite = viewChild.required<ElementRef<HTMLDialogElement>>('dialogueCapacite');
  readonly formCapacite = this.fb.nonNullable.group({
    capacite: [0, [Validators.required, Validators.min(0)]],
    motif: ['', Validators.maxLength(120)],
  });

  readonly tourneesParId = computed(() => new Map(this.tournees().map((t) => [t.id, t])));
  readonly tourneeChoisie = computed(() => this.tourneesParId().get(this.tourneeIdChoisie() ?? '') ?? null);

  /** Bennes déjà pesées ici, par tournée : on ne les propose plus (le serveur refuse un doublon). */
  private readonly bennesRecues = computed(
    () => new Set(this.receptions().map((r) => `${r.tourneeId}|${r.benneRessourceId}`)),
  );

  readonly bennesAReceptionner = computed(() => {
    const tournee = this.tourneeChoisie();
    if (!tournee) return [];
    return tournee.bennes.filter((b) => !this.bennesRecues().has(`${tournee.id}|${b.id}`));
  });

  /** Poids déjà reçu à ce pressoir pour la tournée choisie. */
  readonly poidsDejaRecu = computed(() => {
    const tournee = this.tourneeChoisie();
    if (!tournee) return 0;
    return this.receptions()
      .filter((r) => r.tourneeId === tournee.id)
      .reduce((total, r) => total + r.poids, 0);
  });

  readonly totalRecu = computed(() => this.receptions().reduce((total, r) => total + r.poids, 0));
  readonly bennesDuJour = computed(() => {
    const jour = this.pressoir()?.jour;
    return this.receptions().filter((r) => jour && jourTunis(r.dateReception) === jour).length;
  });

  readonly repartitionQualite = computed(() => {
    const total = this.totalRecu();
    return this.qualites.map((qualite) => {
      const poids = this.receptions()
        .filter((r) => r.qualite === qualite)
        .reduce((somme, r) => somme + r.poids, 0);
      return { qualite, poids, part: total > 0 ? poids / total : 0 };
    });
  });

  /** Libellé lisible d'une benne de l'historique (via la tournée), sinon son identifiant. */
  libelleBenne(reception: ReceptionPressoir): string {
    const tournee = this.tourneesParId().get(reception.tourneeId);
    return tournee?.bennes.find((b) => b.id === reception.benneRessourceId)?.libelle ?? '—';
  }

  ngOnInit(): void {
    this.tourneeService.recevables().subscribe((tournees) => this.tournees.set(tournees));
    // Changer de tournée invalide la benne choisie (elle appartient à l'autre tournée).
    this.form.controls.tourneeId.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((tourneeId) => {
      const benne = this.form.controls.benneRessourceId;
      benne.setValue('', { emitEvent: false });
      if (tourneeId) {
        benne.enable({ emitEvent: false });
      } else {
        benne.disable({ emitEvent: false });
      }
    });

    if (this.estResponsablePressoir()) {
      this.chargerMonProprePressoir();
    } else {
      this.pressoirService.findAll().subscribe((pressoirs) => {
        this.pressoirs.set(pressoirs);
        // Un seul pressoir : rien à chercher, on l'ouvre directement.
        if (pressoirs.length === 1) {
          this.selectionnerPressoir(pressoirs[0].id);
        }
      });
    }
  }

  /**
   * Un RESPONSABLE_PRESSOIR n'a qu'un seul pressoir (diagramme : ResponsablePressoir
   * "1" --> "1" Pressoir) : pas de sélection à faire, on affiche directement le sien
   * — cohérent avec le backend, qui ignore l'id demandé dans l'URL pour ce rôle.
   */
  private chargerMonProprePressoir(): void {
    this.utilisateurService.moi().subscribe({
      next: (moi) => {
        const pressoirId = moi.profil?.pressoirId;
        if (!pressoirId) {
          this.erreur.set('Aucun pressoir ne vous est affecté.');
          return;
        }
        this.pressoirService.findById(pressoirId).subscribe((pressoir) => {
          this.pressoirs.set([pressoir]);
          this.selectionnerPressoir(pressoirId);
        });
      },
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de charger votre pressoir.')),
    });
  }

  selectionnerPressoir(pressoirId: string): void {
    this.pressoirSelectionne.set(pressoirId);
    this.erreur.set(null);
    this.pressoirService.receptionsDuPressoir(pressoirId).subscribe((r) => this.receptions.set(r));
    this.chargerPlanningCapacite(pressoirId);
  }

  private chargerPlanningCapacite(pressoirId: string): void {
    this.pressoirService.capacites(pressoirId).subscribe((jours) => this.planningCapacite.set(jours));
  }

  ouvrirAnnonce(jour: CapaciteJour): void {
    this.jourEdite.set(jour);
    this.formCapacite.reset({ capacite: jour.capacite, motif: jour.annoncee ? (jour.motif ?? '') : '' });
    this.dialogueCapacite().nativeElement.showModal();
  }

  fermerAnnonce(): void {
    this.dialogueCapacite().nativeElement.close();
  }

  choisirMotifCapacite(motif: string): void {
    this.formCapacite.controls.motif.setValue(motif);
  }

  enregistrerAnnonce(): void {
    const jour = this.jourEdite();
    const pressoirId = this.pressoirSelectionne();
    if (!jour || !pressoirId || this.formCapacite.invalid) {
      this.formCapacite.markAllAsTouched();
      return;
    }
    const { capacite, motif } = this.formCapacite.getRawValue();
    this.envoiCapacite.set(true);
    this.pressoirService.annoncerCapacite(pressoirId, jour.jour, capacite, motif.trim() || undefined).subscribe({
      next: () => this.apresAnnonce(pressoirId, capacite === 0 ? 'Fermeture annoncée' : `Capacité de ${capacite} kg annoncée`),
      error: (err) => {
        this.envoiCapacite.set(false);
        this.fermerAnnonce();
        this.erreur.set(messageErreurHttp(err, 'Impossible d’annoncer la capacité.'));
      },
    });
  }

  retablirCapacite(): void {
    const jour = this.jourEdite();
    const pressoirId = this.pressoirSelectionne();
    if (!jour || !pressoirId) return;
    this.envoiCapacite.set(true);
    this.pressoirService.retablirCapacite(pressoirId, jour.jour).subscribe({
      next: () => this.apresAnnonce(pressoirId, 'Capacité habituelle rétablie'),
      error: (err) => {
        this.envoiCapacite.set(false);
        this.erreur.set(messageErreurHttp(err, 'Impossible de rétablir la capacité.'));
      },
    });
  }

  private apresAnnonce(pressoirId: string, message: string): void {
    this.envoiCapacite.set(false);
    this.fermerAnnonce();
    this.toastService.afficher(`${message} : les responsables de collecte sont prévenus.`);
    this.rafraichirPressoir(pressoirId);
  }

  choisirQualite(qualite: QualiteOlive): void {
    this.form.controls.qualite.setValue(qualite);
  }

  /** Message précis : on nomme le premier champ manquant plutôt qu'un message générique. */
  private champManquant(): string | null {
    const c = this.form.controls;
    if (c.tourneeId.invalid) return 'Choisissez la tournée dont provient la benne.';
    if (c.benneRessourceId.invalid || !c.benneRessourceId.value) return 'Choisissez la benne pesée.';
    if (c.poids.invalid) return 'Indiquez le poids pesé (au moins 1 kg).';
    return null;
  }

  enregistrer(): void {
    const pressoirId = this.pressoirSelectionne();
    const pressoir = this.pressoir();
    if (!pressoirId || !pressoir) {
      this.erreur.set('Sélectionnez un pressoir.');
      return;
    }
    const manquant = this.champManquant();
    if (manquant) {
      this.form.markAllAsTouched();
      this.erreur.set(manquant);
      return;
    }
    const valeurs = this.form.getRawValue();
    if (valeurs.poids! > pressoir.capaciteRestanteDuJour) {
      this.erreur.set(
        `Capacité du jour insuffisante : il reste ${pressoir.capaciteRestanteDuJour} kg aujourd’hui ` +
          `(${pressoir.capaciteDuJour} kg ce jour), ${valeurs.poids} kg pesés.`,
      );
      return;
    }
    this.erreur.set(null);
    this.envoiEnCours.set(true);
    const benne = this.bennesAReceptionner().find((b) => b.id === valeurs.benneRessourceId);
    this.pressoirService
      .enregistrerReception(pressoirId, {
        tourneeId: valeurs.tourneeId!,
        benneRessourceId: valeurs.benneRessourceId!,
        poids: valeurs.poids!,
        qualite: valeurs.qualite!,
      })
      .subscribe({
        next: () => {
          this.envoiEnCours.set(false);
          this.toastService.afficher(
            `Réception enregistrée : ${benne?.libelle ?? 'benne'}, ${valeurs.poids} kg (${this.labelsQualite[valeurs.qualite!]}).`,
          );
          // On garde la tournée choisie : souvent plusieurs bennes d'une même tournée arrivent ensemble.
          this.form.reset({ tourneeId: valeurs.tourneeId, benneRessourceId: '', poids: null, qualite: 'EXTRA' });
          this.rafraichirPressoir(pressoirId);
        },
        error: (err) => {
          this.envoiEnCours.set(false);
          this.erreur.set(messageErreurHttp(err, 'Impossible d’enregistrer la réception.'));
        },
      });
  }

  /** Après une réception : capacité restante et historique à jour. */
  private rafraichirPressoir(pressoirId: string): void {
    this.pressoirService.findById(pressoirId).subscribe((maj) =>
      this.pressoirs.update((liste) => liste.map((p) => (p.id === maj.id ? maj : p))),
    );
    this.selectionnerPressoir(pressoirId);
  }
}
