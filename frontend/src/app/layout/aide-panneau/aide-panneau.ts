import { Component, ElementRef, effect, inject, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AideService } from '../../core/services/aide.service';
import { AuthService } from '../../core/services/auth.service';
import { Icone } from '../../shared/icone/icone';

/**
 * Aide contextuelle : panneau latéral qui affiche la fiche d'aide de l'écran
 * courant (pour le rôle de l'utilisateur), ouvert par le bouton « ? ».
 */
@Component({
  imports: [RouterLink, Icone],
  selector: 'app-aide-panneau',
  styleUrl: './aide-panneau.scss',
  templateUrl: './aide-panneau.html',
  host: { '(document:keydown.escape)': 'aide.fermerPanneau()' },
})
export class AidePanneau {
  readonly aide = inject(AideService);
  readonly estConnecte = inject(AuthService).estConnecte;

  private readonly titre = viewChild<ElementRef<HTMLElement>>('titre');

  constructor() {
    // À l'ouverture, le focus va au titre du panneau (lecteurs d'écran, clavier).
    effect(() => this.titre()?.nativeElement.focus());
  }
}
