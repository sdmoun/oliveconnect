import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { Icone } from '../../../shared/icone/icone';
import { TableauDeBord as TableauDeBordData } from '../../../core/models/statistique.model';
import { AuthService } from '../../../core/services/auth.service';
import { StatistiqueService } from '../../../core/services/statistique.service';
import { ToastService } from '../../../core/services/toast.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

/** Une tuile chiffrée : valeur du mois et écart avec le mois précédent. */
interface Tuile {
  libelle: string;
  valeur: string;
  unite: string;
  detail?: string;
  /** Texte signé de l'écart (« +12 % », « −3 pts ») ; null si pas de mois précédent comparable. */
  ecart: string | null;
  /** true si l'écart va dans le bon sens (hausse des kg, baisse du délai…). */
  ecartFavorable: boolean;
}

interface Serie {
  cle: 'quantiteRecoltee' | 'poidsRecu';
  libelle: string;
  /** Classe CSS de la couleur : ordre fixe (série 1 = vert, série 2 = ambre), jamais selon le rang. */
  classe: 'serie-1' | 'serie-2';
}

const QUALITES = [
  { cle: 'EXTRA', libelle: 'Extra', classe: 'serie-1' },
  { cle: 'COURANTE', libelle: 'Courante', classe: 'serie-2' },
  { cle: 'LAMPANTE', libelle: 'Lampante', classe: 'serie-3' },
] as const;

/** Géométrie du graphique d'évolution (unités du viewBox SVG ≈ pixels à pleine largeur). */
const LARGEUR = 640;
const HAUTEUR = 220;
const MARGE = { haut: 18, droite: 8, bas: 28, gauche: 48 };
const LARGEUR_BARRE = 20;
const ECART_BARRES = 2;

const NOMS_MOIS = ['janv.', 'févr.', 'mars', 'avr.', 'mai', 'juin', 'juil.', 'août', 'sept.', 'oct.', 'nov.', 'déc.'];

function periodeDuJour(): string {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
}

function decalerPeriode(periode: string, mois: number): string {
  const [a, m] = periode.split('-').map(Number);
  const d = new Date(a, m - 1 + mois, 1);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
}

/** Graduation « ronde » : 1, 2, 2,5 ou 5 × 10^n, pour des ticks lisibles (0 / 1 000 / 2 000…). */
function maxArrondi(valeur: number): number {
  if (valeur <= 0) return 100;
  const puissance = Math.pow(10, Math.floor(Math.log10(valeur)));
  for (const pas of [1, 2, 2.5, 5, 10]) {
    if (valeur <= pas * puissance) return pas * puissance;
  }
  return 10 * puissance;
}

const nf = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 });
const nf1 = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 1 });

/** Colonne : bout arrondi (4px) côté donnée, carré sur la ligne de base. */
function colonne(x: number, y: number, largeur: number, hauteur: number): string {
  if (hauteur <= 0) return '';
  const r = Math.min(4, hauteur, largeur / 2);
  const bas = y + hauteur;
  return `M${x},${bas}V${y + r}Q${x},${y} ${x + r},${y}H${x + largeur - r}Q${x + largeur},${y} ${x + largeur},${y + r}V${bas}Z`;
}

@Component({
  imports: [DatePipe, DecimalPipe, Icone],
  selector: 'app-tableau-de-bord',
  styleUrl: './tableau-de-bord.scss',
  templateUrl: './tableau-de-bord.html',
})
export class TableauDeBord implements OnInit {
  private readonly statistiqueService = inject(StatistiqueService);
  private readonly authService = inject(AuthService);
  private readonly toastService = inject(ToastService);

  readonly donnees = signal<TableauDeBordData | null>(null);
  readonly chargement = signal(false);
  readonly erreur = signal<string | null>(null);
  readonly recalculEnCours = signal(false);
  readonly periode = signal(periodeDuJour());
  readonly estMoisCourant = computed(() => this.periode() >= periodeDuJour());
  readonly estAdmin = computed(() => this.authService.role() === 'ADMINISTRATEUR');
  readonly vuePressoir = computed(() => this.donnees()?.vue === 'PRESSOIR');
  /** Survol du graphique d'évolution : index du mois sous le pointeur. */
  readonly moisSurvole = signal<number | null>(null);

  readonly qualites = QUALITES;
  readonly largeur = LARGEUR;
  readonly hauteur = HAUTEUR;

  readonly libellePeriode = computed(() => {
    const [a, m] = this.periode().split('-').map(Number);
    return `${['janvier', 'février', 'mars', 'avril', 'mai', 'juin', 'juillet', 'août', 'septembre', 'octobre', 'novembre', 'décembre'][m - 1]} ${a}`;
  });

  // ---------------------------------------------------------------- Chiffres clés

  /** Le chiffre phare : kg récoltés (vue globale) ou kg reçus (vue pressoir). */
  readonly chiffrePhare = computed(() => {
    const d = this.donnees();
    const i = d?.indicateurs;
    if (!d || !i) return null;
    if (d.vue === 'PRESSOIR') {
      return {
        libelle: 'Olives reçues au pressoir',
        valeur: i.poidsRecu ?? 0,
        detail: `${nf.format(i.nbBennes ?? 0)} benne${(i.nbBennes ?? 0) > 1 ? 's' : ''} pesée${(i.nbBennes ?? 0) > 1 ? 's' : ''}`,
        ecart: this.ecartRelatif(i.poidsRecu, d.precedent?.poidsRecu, true),
      };
    }
    const estime = i.quantiteEstimee ?? 0;
    return {
      libelle: 'Olives récoltées',
      valeur: i.quantiteRecoltee ?? 0,
      detail:
        estime > 0
          ? `${nf.format(((i.quantiteRecoltee ?? 0) / estime) * 100)} % des ${nf.format(estime)} kg estimés · ${nf.format(i.nbRecoltes ?? 0)} récolte${(i.nbRecoltes ?? 0) > 1 ? 's' : ''}`
          : 'Aucune récolte terminée ce mois-ci',
      ecart: this.ecartRelatif(i.quantiteRecoltee, d.precedent?.quantiteRecoltee, true),
    };
  });

  readonly tuiles = computed<Tuile[]>(() => {
    const d = this.donnees();
    const i = d?.indicateurs;
    if (!d || !i) return [];
    const p = d.precedent;
    if (d.vue === 'PRESSOIR') {
      return [
        this.tuilePourcentage('Capacité utilisée', i.tauxUtilisationCapacite, p?.tauxUtilisationCapacite, true,
          'des kg que le pressoir pouvait recevoir sur les jours écoulés'),
        this.tuilePourcentage('Remplissage des bennes', i.tauxRemplissageBennes, p?.tauxRemplissageBennes, true,
          'poids pesé / capacité de la benne'),
        this.tuileEntier('Bennes reçues', i.nbBennes, p?.nbBennes, ''),
      ];
    }
    return [
      {
        libelle: 'Reçu au pressoir',
        valeur: nf.format(i.poidsRecu ?? 0),
        unite: 'kg',
        detail: `${nf.format(i.nbBennes ?? 0)} benne${(i.nbBennes ?? 0) > 1 ? 's' : ''}`,
        ...this.ecartEnTuile(this.ecartRelatif(i.poidsRecu, p?.poidsRecu, true)),
      },
      this.tuileEntier('Tournées terminées', i.nbTourneesTerminees, p?.nbTourneesTerminees, ''),
      {
        libelle: 'Délai moyen de collecte',
        valeur: i.delaiMoyenCollecteHeures != null ? nf1.format(i.delaiMoyenCollecteHeures) : '—',
        unite: i.delaiMoyenCollecteHeures != null ? 'h' : '',
        detail: 'de la demande au départ de la tournée',
        // Un délai qui baisse est une bonne nouvelle.
        ...this.ecartEnTuile(this.ecartRelatif(i.delaiMoyenCollecteHeures, p?.delaiMoyenCollecteHeures, false)),
      },
      this.tuilePourcentage('Remplissage des bennes', i.tauxRemplissageBennes, p?.tauxRemplissageBennes, true,
        'poids pesé / capacité de la benne'),
    ];
  });

  // ---------------------------------------------------------------- Évolution sur 6 mois

  readonly series = computed<Serie[]>(() =>
    this.vuePressoir()
      ? [{ cle: 'poidsRecu', libelle: 'Reçu au pressoir', classe: 'serie-1' }]
      : [
          { cle: 'quantiteRecoltee', libelle: 'Récolté', classe: 'serie-1' },
          { cle: 'poidsRecu', libelle: 'Reçu au pressoir', classe: 'serie-2' },
        ],
  );

  readonly graphique = computed(() => {
    const tendance = this.donnees()?.tendance ?? [];
    const series = this.series();
    const max = maxArrondi(Math.max(0, ...tendance.flatMap((t) => series.map((s) => t[s.cle]))));
    const zoneH = HAUTEUR - MARGE.haut - MARGE.bas;
    const zoneL = LARGEUR - MARGE.gauche - MARGE.droite;
    const pas = tendance.length > 0 ? zoneL / tendance.length : zoneL;
    const largeurGroupe = series.length * LARGEUR_BARRE + (series.length - 1) * ECART_BARRES;
    const y = (v: number) => MARGE.haut + zoneH - (v / max) * zoneH;
    const ticks = [0, 0.25, 0.5, 0.75, 1].map((f) => ({
      y: y(f * max),
      texte: max * f >= 10000 ? `${nf1.format((max * f) / 1000)} k` : nf.format(max * f),
    }));
    const mois = tendance.map((t, i) => {
      const xGroupe = MARGE.gauche + i * pas + (pas - largeurGroupe) / 2;
      const [, m] = t.periode.split('-').map(Number);
      return {
        periode: t.periode,
        libelle: NOMS_MOIS[m - 1],
        xCentre: MARGE.gauche + i * pas + pas / 2,
        xZone: MARGE.gauche + i * pas,
        largeurZone: pas,
        courant: i === tendance.length - 1,
        barres: series.map((s, k) => {
          const valeur = t[s.cle];
          const x = xGroupe + k * (LARGEUR_BARRE + ECART_BARRES);
          // Étiquette sélective : seulement la barre la plus haute du mois courant. L'étiquette
          // d'une barre plus basse tomberait sur sa voisine ; infobulle et tableau portent les autres valeurs.
          const plusHaute = series.every((autre) => t[autre.cle] <= valeur);
          return { serie: s, valeur, x, etiquette: plusHaute && valeur > 0,
                   d: colonne(x, y(valeur), LARGEUR_BARRE, MARGE.haut + zoneH - y(valeur)), yHaut: y(valeur) };
        }),
      };
    });
    return { ticks, mois, base: MARGE.haut + zoneH, gauche: MARGE.gauche, droite: LARGEUR - MARGE.droite, vide: max === 100 && tendance.every((t) => series.every((s) => t[s.cle] === 0)) };
  });

  readonly infobulle = computed(() => {
    const i = this.moisSurvole();
    const g = this.graphique();
    if (i === null || !g.mois[i]) return null;
    const m = g.mois[i];
    const [a, mm] = m.periode.split('-').map(Number);
    return {
      titre: `${NOMS_MOIS[mm - 1]} ${a}`,
      gauchePourcent: (m.xCentre / LARGEUR) * 100,
      // Près du bord droit, l'infobulle s'ouvre vers la gauche (elle ne sort pas de la carte).
      versLaGauche: m.xCentre / LARGEUR > 0.7,
      lignes: m.barres.map((b) => ({ classe: b.serie.classe, libelle: b.serie.libelle, valeur: `${nf.format(b.valeur)} kg` })),
    };
  });

  // ---------------------------------------------------------------- Qualité, pressoirs, vergers

  readonly repartitionQualite = computed(() => {
    const r = this.donnees()?.indicateurs?.repartitionQualite ?? {};
    const total = QUALITES.reduce((t, q) => t + (r[q.cle] ?? 0), 0);
    return {
      total,
      parts: QUALITES.map((q) => {
        const kg = r[q.cle] ?? 0;
        const part = total > 0 ? kg / total : 0;
        return { ...q, kg, part, etiquette: part >= 0.12 };
      }),
    };
  });

  readonly vergers = computed(() => {
    const vergers = this.donnees()?.vergers ?? [];
    const max = Math.max(1, ...vergers.map((v) => Math.max(v.quantiteRecoltee, v.quantiteEstimee)));
    return vergers.map((v) => ({
      ...v,
      largeurRecolte: (v.quantiteRecoltee / max) * 100,
      positionEstime: (v.quantiteEstimee / max) * 100,
      ecart: v.quantiteEstimee > 0 ? (v.quantiteRecoltee - v.quantiteEstimee) / v.quantiteEstimee : null,
    }));
  });

  ngOnInit(): void {
    this.charger();
  }

  changerPeriode(periode: string): void {
    if (!periode) return;
    this.periode.set(periode > periodeDuJour() ? periodeDuJour() : periode);
    this.charger();
  }

  moisPrecedent(): void {
    this.changerPeriode(decalerPeriode(this.periode(), -1));
  }

  moisSuivant(): void {
    if (!this.estMoisCourant()) this.changerPeriode(decalerPeriode(this.periode(), 1));
  }

  recalculer(): void {
    this.recalculEnCours.set(true);
    this.statistiqueService.recalculer(this.periode()).subscribe({
      next: () => {
        this.recalculEnCours.set(false);
        this.toastService.afficher(`Indicateurs de ${this.libellePeriode()} recalculés.`);
        this.charger();
      },
      error: (err) => {
        this.recalculEnCours.set(false);
        this.erreur.set(messageErreurHttp(err, 'Le recalcul a échoué.'));
      },
    });
  }

  /** Le rendu précédent reste affiché (atténué) pendant le rechargement : pas de saut de mise en page. */
  private charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.moisSurvole.set(null);
    this.statistiqueService.tableauDeBord(this.periode()).subscribe({
      next: (d) => {
        this.donnees.set(d);
        this.chargement.set(false);
      },
      error: (err) => {
        this.chargement.set(false);
        this.erreur.set(messageErreurHttp(err, 'Impossible de charger le tableau de bord.'));
      },
    });
  }

  etatCapacite(taux: number | null): 'normal' | 'tendu' | 'sature' {
    if (taux == null) return 'normal';
    return taux >= 1 ? 'sature' : taux >= 0.85 ? 'tendu' : 'normal';
  }

  // ---------------------------------------------------------------- Écarts avec le mois précédent

  private ecartRelatif(actuel: number | null | undefined, precedent: number | null | undefined, hausseFavorable: boolean) {
    if (actuel == null || precedent == null || precedent === 0) return null;
    const variation = (actuel - precedent) / precedent;
    if (Math.abs(variation) < 0.005) return { texte: '= mois préc.', favorable: true };
    return {
      texte: `${variation > 0 ? '+' : '−'}${nf.format(Math.abs(variation) * 100)} % vs mois préc.`,
      favorable: variation > 0 === hausseFavorable,
    };
  }

  private ecartEnTuile(e: { texte: string; favorable: boolean } | null) {
    return { ecart: e?.texte ?? null, ecartFavorable: e?.favorable ?? true };
  }

  private tuilePourcentage(libelle: string, actuel: number | null, precedent: number | null | undefined,
                           hausseFavorable: boolean, detail: string): Tuile {
    let ecart: { texte: string; favorable: boolean } | null = null;
    if (actuel != null && precedent != null) {
      // Pour un taux, l'écart se lit en points, pas en pourcentage d'un pourcentage.
      const points = (actuel - precedent) * 100;
      ecart = Math.abs(points) < 0.5
        ? { texte: '= mois préc.', favorable: true }
        : { texte: `${points > 0 ? '+' : '−'}${nf.format(Math.abs(points))} pts vs mois préc.`, favorable: points > 0 === hausseFavorable };
    }
    return {
      libelle,
      valeur: actuel != null ? nf.format(actuel * 100) : '—',
      unite: actuel != null ? '%' : '',
      detail,
      ...this.ecartEnTuile(ecart),
    };
  }

  private tuileEntier(libelle: string, actuel: number | null, precedent: number | null | undefined, detail: string): Tuile {
    return {
      libelle,
      valeur: nf.format(actuel ?? 0),
      unite: '',
      detail: detail || undefined,
      ...this.ecartEnTuile(this.ecartRelatif(actuel, precedent, true)),
    };
  }
}
