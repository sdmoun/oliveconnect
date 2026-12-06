import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { Icone } from '../../../shared/icone/icone';
import { DatePipe, DecimalPipe, formatDate } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { LABELS_TYPE_RESSOURCE, TypeRessource } from '../../../core/models/enums';
import { Pressoir } from '../../../core/models/pressoir.model';
import { DisponibiliteRessource } from '../../../core/models/ressource.model';
import { Utilisateur } from '../../../core/models/utilisateur.model';
import { RecolteService } from '../../../core/services/recolte.service';
import { PressoirService } from '../../../core/services/pressoir.service';
import { RessourceService } from '../../../core/services/ressource.service';
import { ToastService } from '../../../core/services/toast.service';
import { TourneeService } from '../../../core/services/tournee.service';
import { UtilisateurService } from '../../../core/services/utilisateur.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

/** Fuseau métier (Africa/Tunis, UTC+1 toute l'année) : le jour d'une tournée ne dépend pas du navigateur. */
const FUSEAU_METIER = '+0100';
const DECALAGE_ISO = '+01:00';
const ORDRE_TYPES: TypeRessource[] = ['BENNE', 'TRACTEUR', 'OUVRIER', 'MATERIEL'];

/** Une récolte proposée à la sélection : déjà dans la tournée (modification) ou validée en attente. */
interface RecolteChoix {
  id: string;
  vergerNom: string;
  agriculteurNom: string;
  quantiteEstimee: number;
  dateSouhaitee?: string;
  pluieRecente24h?: boolean;
  dejaDansLaTournee: boolean;
}

/**
 * Écran double :
 * - /tournees/planifier            → nouvelle tournée (?recolte=<id> pré-coche une récolte
 *                                    et reprend sa date souhaitée, depuis la file de validation) ;
 * - /tournees/:id/modifier         → ajout / retrait de récoltes et de ressources sur une
 *                                    tournée PLANIFIEE (date figée).
 * Les ressources affichées sont celles de la date de la tournée, avec leur disponibilité
 * exacte ce jour-là (les indisponibles sont grisées, avec le motif).
 */
@Component({
  imports: [Icone, DatePipe, DecimalPipe, ReactiveFormsModule, RouterLink],
  selector: 'app-planifier-tournee',
  styleUrl: './planifier-tournee.scss',
  templateUrl: './planifier-tournee.html',
})
export class PlanifierTournee implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly recolteService = inject(RecolteService);
  private readonly ressourceService = inject(RessourceService);
  private readonly utilisateurService = inject(UtilisateurService);
  private readonly tourneeService = inject(TourneeService);
  private readonly toastService = inject(ToastService);
  private readonly pressoirService = inject(PressoirService);

  /** Capacité des pressoirs le jour choisi, telle que communiquée par leurs responsables. */
  readonly pressoirsDuJour = signal<Pressoir[]>([]);
  readonly placeTotalePressoirs = computed(() => this.pressoirsDuJour().reduce((t, p) => t + p.capaciteRestanteDuJour, 0));
  readonly quantiteEstimeeChoisie = computed(() =>
    this.recoltes()
      .filter((r) => this.recolteIdsChoisies().has(r.id))
      .reduce((t, r) => t + r.quantiteEstimee, 0),
  );

  readonly labelsType = LABELS_TYPE_RESSOURCE;
  readonly fuseau = FUSEAU_METIER;
  readonly dateMinimum = formatDate(new Date(), 'yyyy-MM-dd', 'fr-FR', FUSEAU_METIER);

  /** Renseigné en mode modification. */
  readonly tourneeId = signal<string | null>(null);
  readonly modeModification = computed(() => this.tourneeId() !== null);
  readonly modifiable = signal(true);

  readonly chefsEquipe = signal<Utilisateur[]>([]);
  readonly recoltes = signal<RecolteChoix[]>([]);
  readonly ressources = signal<DisponibiliteRessource[]>([]);
  readonly dateChoisie = signal<string>('');
  readonly chargementRessources = signal(false);
  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);

  readonly recolteIdsChoisies = signal<Set<string>>(new Set());
  readonly ressourceIdsChoisies = signal<Set<string>>(new Set());
  /** Ressources encore cochées mais tombées en panne : le serveur refusera tant qu'elles ne sont pas remplacées. */
  readonly ressourcesEnPanneChoisies = computed(() =>
    this.ressources().filter((r) => r.statut !== 'DISPONIBLE' && this.ressourceIdsChoisies().has(r.id)),
  );

  readonly ressourcesParType = computed(() =>
    ORDRE_TYPES.map((type) => ({ type, ressources: this.ressources().filter((r) => r.type === type) })).filter(
      (groupe) => groupe.ressources.length > 0,
    ),
  );
  readonly nombreDisponibles = computed(() => this.ressources().filter((r) => r.disponible).length);

  readonly form = this.fb.group({
    dateTournee: ['', Validators.required],
    chefEquipeId: ['', Validators.required],
  });

  ngOnInit(): void {
    this.utilisateurService.findByRole('CHEF_EQUIPE').subscribe((u) => this.chefsEquipe.set(u));
    this.form.controls.dateTournee.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((date) => this.surChangementDate(date ?? ''));

    const id = this.route.snapshot.paramMap.get('id');
    if (id) {
      this.chargerTourneeAModifier(id);
    } else {
      this.chargerNouvelle(this.route.snapshot.queryParamMap.get('recolte'));
    }
  }

  private chargerNouvelle(recoltePreselectionnee: string | null): void {
    this.recolteService.findAll('VALIDEE').subscribe((validees) => {
      this.recoltes.set(validees.map((r) => ({ ...r, dejaDansLaTournee: false })));
      const recolte = validees.find((r) => r.id === recoltePreselectionnee);
      if (recolte) {
        this.recolteIdsChoisies.set(new Set([recolte.id]));
        // Date proposée : la date souhaitée par l'agriculteur, si elle n'est pas passée.
        const jourSouhaite = this.jour(recolte.dateSouhaitee);
        if (jourSouhaite >= this.dateMinimum) {
          this.form.controls.dateTournee.setValue(jourSouhaite);
        }
      }
    });
  }

  private chargerTourneeAModifier(id: string): void {
    this.tourneeId.set(id);
    forkJoin({ tournee: this.tourneeService.details(id), validees: this.recolteService.findAll('VALIDEE') }).subscribe({
      next: ({ tournee, validees }) => {
        if (tournee.statut !== 'PLANIFIEE') {
          this.modifiable.set(false);
          this.erreur.set('Cette tournée ne peut plus être modifiée : elle n’est plus au statut « Planifiée ».');
        }
        this.recoltes.set([
          ...tournee.recoltes.map((r) => ({ ...r, dejaDansLaTournee: true })),
          ...validees.map((r) => ({ ...r, dejaDansLaTournee: false })),
        ]);
        this.recolteIdsChoisies.set(new Set(tournee.recoltes.map((r) => r.id)));
        this.ressourceIdsChoisies.set(new Set(tournee.ressources.map((r) => r.ressourceId)));
        this.form.patchValue({ chefEquipeId: tournee.chefEquipeId });
        this.form.controls.dateTournee.setValue(this.jour(tournee.dateTournee));
        // La date d'une tournée existante n'est pas modifiable.
        this.form.controls.dateTournee.disable({ emitEvent: false });
      },
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de charger la tournée.')),
    });
  }

  /** Jour (YYYY-MM-DD) d'un instant ISO, dans le fuseau métier. */
  private jour(iso: string): string {
    return formatDate(iso, 'yyyy-MM-dd', 'fr-FR', FUSEAU_METIER);
  }

  private surChangementDate(date: string): void {
    this.dateChoisie.set(date);
    if (!date) {
      this.ressources.set([]);
      this.pressoirsDuJour.set([]);
      return;
    }
    this.pressoirService.findAll(date).subscribe({
      next: (pressoirs) => this.pressoirsDuJour.set(pressoirs),
      error: () => this.pressoirsDuJour.set([]),
    });
    this.chargementRessources.set(true);
    this.ressourceService.disponibilite(date, this.tourneeId() ?? undefined).subscribe({
      next: (ressources) => {
        this.ressources.set(ressources);
        this.chargementRessources.set(false);
        // Une ressource cochée qui n'est plus libre à la nouvelle date est décochée
        // (sauf, en modification, celles déjà affectées à cette tournée).
        const libres = new Set(ressources.filter((r) => r.disponible).map((r) => r.id));
        if (!this.modeModification()) {
          this.ressourceIdsChoisies.update((choix) => new Set([...choix].filter((id) => libres.has(id))));
        }
      },
      error: (err) => {
        this.chargementRessources.set(false);
        this.erreur.set(messageErreurHttp(err, 'Impossible de charger la disponibilité des ressources.'));
      },
    });
  }

  /** Une ressource indisponible ne peut pas être cochée ; si elle l'est déjà (modification), on peut la décocher. */
  ressourceVerrouillee(ressource: DisponibiliteRessource): boolean {
    return !ressource.disponible && !this.ressourceIdsChoisies().has(ressource.id);
  }

  basculerRecolte(id: string): void {
    this.recolteIdsChoisies.update((choix) => this.basculer(choix, id));
  }

  basculerRessource(id: string): void {
    this.ressourceIdsChoisies.update((choix) => this.basculer(choix, id));
  }

  private basculer(ensemble: Set<string>, id: string): Set<string> {
    const copie = new Set(ensemble);
    if (copie.has(id)) {
      copie.delete(id);
    } else {
      copie.add(id);
    }
    return copie;
  }

  /** Message précis : nomme ce qui manque. */
  private champsManquants(): string[] {
    const manquants: string[] = [];
    const valeurs = this.form.getRawValue();
    if (!valeurs.dateTournee) manquants.push('la date de la tournée');
    if (!valeurs.chefEquipeId) manquants.push('le chef d’équipe');
    if (this.recolteIdsChoisies().size === 0) manquants.push('au moins une récolte');
    const types = this.ressources().filter((r) => this.ressourceIdsChoisies().has(r.id)).map((r) => r.type);
    if (!types.includes('BENNE')) manquants.push('au moins une benne (transport des olives au pressoir)');
    return manquants;
  }

  soumettre(): void {
    const manquants = this.champsManquants();
    if (manquants.length > 0) {
      this.form.markAllAsTouched();
      this.erreur.set('Il manque : ' + manquants.join(', ') + '.');
      return;
    }
    this.erreur.set(null);
    this.enCours.set(true);

    const valeurs = this.form.getRawValue();
    // Créneau par défaut 06:00 – 14:00 (heure de Tunis) le jour de la tournée.
    const instant = (heure: string) => new Date(`${valeurs.dateTournee}T${heure}:00${DECALAGE_ISO}`);
    const ressources = [...this.ressourceIdsChoisies()].map((ressourceId) => ({
      ressourceId,
      creneauDebut: instant('06:00').toISOString(),
      creneauFin: instant('14:00').toISOString(),
    }));
    const recolteIds = [...this.recolteIdsChoisies()];
    const id = this.tourneeId();

    const requete = id
      ? this.tourneeService.modifier(id, { chefEquipeId: valeurs.chefEquipeId!, recolteIds, ressources })
      : this.tourneeService.planifier({
          dateTournee: instant('06:00').toISOString(),
          chefEquipeId: valeurs.chefEquipeId!,
          recolteIds,
          ressources,
        });

    requete.subscribe({
      next: () => {
        this.enCours.set(false);
        const jour = formatDate(`${valeurs.dateTournee}T12:00:00`, 'EEEE d MMMM', 'fr-FR');
        this.toastService.afficher(id ? `Tournée du ${jour} modifiée.` : `Tournée planifiée le ${jour}.`);
        this.router.navigate(['/tournees']);
      },
      error: (err) => {
        this.enCours.set(false);
        this.erreur.set(
          messageErreurHttp(err, id ? 'Impossible de modifier la tournée.' : 'Impossible de planifier la tournée.'),
        );
      },
    });
  }
}
