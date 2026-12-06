import { DatePipe, formatDate } from '@angular/common';
import { Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  LABELS_STATUT_RESSOURCE,
  LABELS_STATUT_TOURNEE,
  LABELS_TYPE_RESSOURCE,
  StatutRessource,
  TypeRessource,
} from '../../../core/models/enums';
import { CalendrierRessourceEntry, DisponibiliteRessource } from '../../../core/models/ressource.model';
import { TourneeDetail } from '../../../core/models/tournee.model';
import { AuthService } from '../../../core/services/auth.service';
import { RessourceService } from '../../../core/services/ressource.service';
import { ToastService } from '../../../core/services/toast.service';
import { TourneeService } from '../../../core/services/tournee.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';
import { Icone } from '../../../shared/icone/icone';

/** Fuseau métier (Africa/Tunis, UTC+1 toute l'année). */
const FUSEAU_METIER = '+0100';
const JOUR_MS = 86_400_000;

type FiltreDisponibilite = 'toutes' | 'disponibles' | 'indisponibles';
type Vue = 'inventaire' | 'calendrier';

/** Nature proposée pour le matériel de récolte (texte libre aussi accepté). */
const NATURES_MATERIEL = ['Filet', 'Vibrateur', 'Peigne', 'Échelle', 'Caisse'];

function jourTunis(date: Date | string): string {
  return formatDate(date, 'yyyy-MM-dd', 'fr-FR', FUSEAU_METIER);
}

/** Lundi (aaaa-mm-jj) de la semaine du jour donné. */
function lundiDe(jour: string): string {
  const d = new Date(`${jour}T12:00:00Z`);
  const decalage = (d.getUTCDay() + 6) % 7;
  return new Date(d.getTime() - decalage * JOUR_MS).toISOString().slice(0, 10);
}

function ajouterJours(jour: string, n: number): string {
  return new Date(new Date(`${jour}T12:00:00Z`).getTime() + n * JOUR_MS).toISOString().slice(0, 10);
}

/**
 * Ressources de la coopérative (ouvriers saisonniers, tracteurs, bennes, matériel) :
 * inventaire à une date choisie, état de chaque ressource, et calendrier des tournées
 * de la semaine. Seuls RESPONSABLE_LOGISTIQUE et ADMINISTRATEUR modifient (comme les
 * @PreAuthorize du backend) ; le responsable de collecte consulte.
 */
@Component({
  imports: [ReactiveFormsModule, DatePipe, Icone],
  selector: 'app-liste-ressources',
  styleUrl: './liste-ressources.scss',
  templateUrl: './liste-ressources.html',
})
export class ListeRessources implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly ressourceService = inject(RessourceService);
  private readonly tourneeService = inject(TourneeService);
  private readonly toastService = inject(ToastService);
  private readonly authService = inject(AuthService);

  readonly labelsType = LABELS_TYPE_RESSOURCE;
  readonly labelsStatut = LABELS_STATUT_RESSOURCE;
  readonly labelsStatutTournee = LABELS_STATUT_TOURNEE;
  readonly types: TypeRessource[] = ['OUVRIER', 'TRACTEUR', 'BENNE', 'MATERIEL'];
  readonly statuts: StatutRessource[] = ['DISPONIBLE', 'MAINTENANCE', 'INDISPONIBLE'];
  readonly naturesMateriel = NATURES_MATERIEL;
  readonly exemplesLibelle: Record<TypeRessource, string> = {
    OUVRIER: 'ex. Équipe de cueillette D',
    TRACTEUR: 'ex. Tracteur Massey 3',
    BENNE: 'ex. Benne 3',
    MATERIEL: 'ex. Filets lot 2',
  };
  readonly iconesType: Record<TypeRessource, string> = {
    OUVRIER: 'comptes',
    TRACTEUR: 'tournee',
    BENNE: 'recolte',
    MATERIEL: 'ressource',
  };

  readonly peutGerer = computed(() => ['RESPONSABLE_LOGISTIQUE', 'ADMINISTRATEUR'].includes(this.authService.role() ?? ''));

  readonly vue = signal<Vue>('inventaire');
  readonly aujourdhui = jourTunis(new Date());
  readonly date = signal(this.aujourdhui);
  readonly filtre = signal<FiltreDisponibilite>('toutes');
  readonly typeFiltre = signal<TypeRessource | null>(null);
  readonly recherche = signal('');
  readonly ressources = signal<DisponibiliteRessource[]>([]);
  readonly chargement = signal(false);
  readonly erreur = signal<string | null>(null);

  readonly ressourcesFiltrees = computed(() => {
    const filtre = this.filtre();
    const type = this.typeFiltre();
    const terme = this.recherche().trim().toLowerCase();
    return this.ressources().filter(
      (r) =>
        (filtre === 'toutes' || (filtre === 'disponibles' ? r.disponible : !r.disponible)) &&
        (!type || r.type === type) &&
        (!terme || r.libelle.toLowerCase().includes(terme) || this.resumeAttributs(r).toLowerCase().includes(terme)),
    );
  });
  readonly nombreDisponibles = computed(() => this.ressources().filter((r) => r.disponible).length);
  readonly compteParType = computed(() => {
    const comptes: Record<TypeRessource, number> = { OUVRIER: 0, TRACTEUR: 0, BENNE: 0, MATERIEL: 0 };
    this.ressources().forEach((r) => comptes[r.type]++);
    return comptes;
  });

  readonly calendrierRessourceId = signal<string | null>(null);
  readonly calendrierEntrees = signal<CalendrierRessourceEntry[]>([]);

  // --- Création / modification ------------------------------------------------------
  readonly panneau = signal<'ferme' | 'creation' | 'modification'>('ferme');
  private ressourceModifiee: DisponibiliteRessource | null = null;

  readonly form = this.fb.group({
    type: ['OUVRIER' as TypeRessource, Validators.required],
    libelle: ['', [Validators.required, Validators.maxLength(80)]],
    specialite: [''],
    immatriculation: [''],
    capaciteKg: [null as number | null],
    nature: [''],
    quantiteDisponible: [1 as number | null],
  });
  readonly typeChoisi = signal<TypeRessource>('OUVRIER');

  // --- Changement d'état ------------------------------------------------------------
  private readonly dialogueStatut = viewChild.required<ElementRef<HTMLDialogElement>>('dialogueStatut');
  readonly changement = signal<{ ressource: DisponibiliteRessource; statut: StatutRessource } | null>(null);
  readonly tourneesAVenir = signal<CalendrierRessourceEntry[] | null>(null);
  readonly envoiStatut = signal(false);

  // --- Calendrier de la semaine -----------------------------------------------------
  readonly lundi = signal(lundiDe(this.aujourdhui));
  readonly jours = computed(() => Array.from({ length: 7 }, (_, i) => ajouterJours(this.lundi(), i)));
  readonly tourneesSemaine = signal<TourneeDetail[]>([]);
  /** « ressourceId|jour » → tournée : une ressource n'est mobilisée que sur une tournée par jour. */
  readonly occupation = computed(() => {
    const carte = new Map<string, TourneeDetail>();
    for (const tournee of this.tourneesSemaine()) {
      if (tournee.statut === 'ANNULEE') continue;
      const jour = jourTunis(tournee.dateTournee);
      tournee.ressources.forEach((r) => carte.set(`${r.ressourceId}|${jour}`, tournee));
    }
    return carte;
  });
  readonly tourneesParJour = computed(() => {
    const parJour = new Map<string, number>();
    this.tourneesSemaine()
      .filter((t) => t.statut !== 'ANNULEE')
      .forEach((t) => parJour.set(jourTunis(t.dateTournee), (parJour.get(jourTunis(t.dateTournee)) ?? 0) + 1));
    return parJour;
  });

  ngOnInit(): void {
    this.charger();
    this.form.controls.type.valueChanges.subscribe((type) => this.typeChoisi.set(type ?? 'OUVRIER'));
  }

  charger(): void {
    if (!this.date()) return;
    this.chargement.set(true);
    this.ressourceService.disponibilite(this.date()).subscribe({
      next: (ressources) => {
        this.ressources.set(ressources);
        this.chargement.set(false);
      },
      error: (err) => {
        this.chargement.set(false);
        this.erreur.set(messageErreurHttp(err, 'Impossible de charger les ressources.'));
      },
    });
  }

  changerVue(vue: Vue): void {
    this.vue.set(vue);
    if (vue === 'calendrier') this.chargerSemaine();
  }

  surChangementDate(event: Event): void {
    this.date.set((event.target as HTMLInputElement).value);
    this.charger();
  }

  surChangementFiltre(event: Event): void {
    this.filtre.set((event.target as HTMLSelectElement).value as FiltreDisponibilite);
  }

  /** « 800 kg », « 123 TU 4567 », « Vibrateur × 4 »… : attributs lisibles d'une ressource. */
  resumeAttributs(r: { type: TypeRessource; attributsSpecifiques?: Record<string, unknown> }): string {
    const a = r.attributsSpecifiques ?? {};
    switch (r.type) {
      case 'BENNE':
        return a['capaciteKg'] ? `${a['capaciteKg']} kg` : '';
      case 'TRACTEUR':
        return (a['immatriculation'] as string) ?? '';
      case 'OUVRIER':
        return (a['specialite'] as string) ?? '';
      case 'MATERIEL':
        return a['nature'] ? `${a['nature']} × ${a['quantiteDisponible'] ?? 1}` : '';
    }
  }

  // --- Création / modification -------------------------------------------------------

  ouvrirCreation(): void {
    this.ressourceModifiee = null;
    this.form.reset({ type: this.typeFiltre() ?? 'OUVRIER', libelle: '', quantiteDisponible: 1 });
    this.form.controls.type.enable();
    this.erreur.set(null);
    this.panneau.set('creation');
  }

  ouvrirModification(ressource: DisponibiliteRessource): void {
    const a = ressource.attributsSpecifiques ?? {};
    this.ressourceModifiee = ressource;
    this.form.reset({
      type: ressource.type,
      libelle: ressource.libelle,
      specialite: (a['specialite'] as string) ?? '',
      immatriculation: (a['immatriculation'] as string) ?? '',
      capaciteKg: (a['capaciteKg'] as number) ?? null,
      nature: (a['nature'] as string) ?? '',
      quantiteDisponible: (a['quantiteDisponible'] as number) ?? 1,
    });
    this.form.controls.type.disable(); // le type d'une ressource ne change pas
    this.erreur.set(null);
    this.panneau.set('modification');
  }

  fermerPanneau(): void {
    this.panneau.set('ferme');
  }

  choisirNature(nature: string): void {
    this.form.controls.nature.setValue(nature);
  }

  /** Mêmes règles que le serveur (AttributsRessource) : message précis avant l'envoi. */
  private attributs(): Record<string, unknown> | string {
    const v = this.form.getRawValue();
    switch (v.type) {
      case 'BENNE':
        if (!v.capaciteKg || v.capaciteKg <= 0) return 'Indiquez la capacité de la benne (kg).';
        return { capaciteKg: v.capaciteKg };
      case 'MATERIEL':
        if (!v.nature?.trim()) return 'Précisez la nature du matériel (filet, vibrateur…).';
        if (!v.quantiteDisponible || v.quantiteDisponible < 1 || !Number.isInteger(v.quantiteDisponible))
          return 'La quantité doit être un nombre entier d’au moins 1.';
        return { nature: v.nature.trim(), quantiteDisponible: v.quantiteDisponible };
      case 'TRACTEUR':
        return v.immatriculation?.trim() ? { immatriculation: v.immatriculation.trim() } : {};
      default:
        return v.specialite?.trim() ? { specialite: v.specialite.trim() } : {};
    }
  }

  enregistrer(): void {
    if (this.form.controls.libelle.invalid) {
      this.form.markAllAsTouched();
      this.erreur.set('Il manque le libellé de la ressource.');
      return;
    }
    const attributs = this.attributs();
    if (typeof attributs === 'string') {
      this.erreur.set(attributs);
      return;
    }
    this.erreur.set(null);
    const v = this.form.getRawValue();
    const modifiee = this.ressourceModifiee;
    const requete$ = modifiee
      ? this.ressourceService.modifier(modifiee.id, { libelle: v.libelle!.trim(), attributsSpecifiques: attributs })
      : this.ressourceService.create({ type: v.type!, libelle: v.libelle!.trim(), attributsSpecifiques: attributs });
    requete$.subscribe({
      next: (r) => {
        this.toastService.afficher(modifiee ? `${r.libelle} mise à jour.` : `${r.libelle} ajoutée à l’inventaire.`);
        this.panneau.set('ferme');
        this.charger();
      },
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible d’enregistrer la ressource.')),
    });
  }

  // --- Changement d'état --------------------------------------------------------------

  /**
   * Remise en service : immédiate. Maintenance / hors service : on montre d'abord les
   * tournées à venir qui comptent sur cette ressource (le serveur préviendra leurs
   * responsables), pour que le changement soit fait en connaissance de cause.
   */
  demanderStatut(ressource: DisponibiliteRessource, statut: StatutRessource): void {
    if (ressource.statut === statut) return;
    if (statut === 'DISPONIBLE') {
      this.appliquerStatut(ressource, statut);
      return;
    }
    this.changement.set({ ressource, statut });
    this.tourneesAVenir.set(null);
    this.dialogueStatut().nativeElement.showModal();
    this.ressourceService.calendrier(ressource.id).subscribe((entrees) =>
      this.tourneesAVenir.set(
        entrees.filter(
          (e) => (e.statutTournee === 'PLANIFIEE' || e.statutTournee === 'EN_COURS') && jourTunis(e.dateTournee) >= this.aujourdhui,
        ),
      ),
    );
  }

  fermerDialogueStatut(): void {
    this.dialogueStatut().nativeElement.close();
  }

  confirmerStatut(): void {
    const c = this.changement();
    if (c) this.appliquerStatut(c.ressource, c.statut);
  }

  private appliquerStatut(ressource: DisponibiliteRessource, statut: StatutRessource): void {
    this.envoiStatut.set(true);
    this.ressourceService.changerStatut(ressource.id, statut).subscribe({
      next: (resultat) => {
        this.envoiStatut.set(false);
        if (this.dialogueStatut().nativeElement.open) this.dialogueStatut().nativeElement.close();
        const n = resultat.tourneesImpactees.length;
        this.toastService.afficher(
          `${ressource.libelle} : ${this.labelsStatut[statut].toLowerCase()}` +
            (statut !== 'DISPONIBLE' && n > 0 ? ` — ${n} tournée(s) concernée(s), responsables prévenus.` : '.'),
        );
        this.charger();
        if (this.vue() === 'calendrier') this.chargerSemaine();
      },
      error: (err) => {
        this.envoiStatut.set(false);
        this.erreur.set(messageErreurHttp(err, 'Impossible de changer l’état de la ressource.'));
      },
    });
  }

  voirCalendrier(ressource: DisponibiliteRessource): void {
    if (this.calendrierRessourceId() === ressource.id) {
      this.calendrierRessourceId.set(null);
      return;
    }
    this.ressourceService.calendrier(ressource.id).subscribe((entrees) => {
      this.calendrierEntrees.set(entrees);
      this.calendrierRessourceId.set(ressource.id);
    });
  }

  // --- Calendrier de la semaine -------------------------------------------------------

  chargerSemaine(): void {
    const jours = this.jours();
    this.tourneeService.findAll({ du: jours[0], au: jours[6] }).subscribe({
      next: (tournees) => this.tourneesSemaine.set(tournees),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de charger le calendrier des tournées.')),
    });
  }

  changerSemaine(decalage: number): void {
    this.lundi.set(decalage === 0 ? lundiDe(this.aujourdhui) : ajouterJours(this.lundi(), 7 * decalage));
    this.chargerSemaine();
  }

  tourneeDe(ressourceId: string, jour: string): TourneeDetail | undefined {
    return this.occupation().get(`${ressourceId}|${jour}`);
  }

  dateJour(jour: string): string {
    return `${jour}T12:00:00Z`;
  }
}
