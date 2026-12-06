import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { AideService } from './core/services/aide.service';
import { AuthService } from './core/services/auth.service';
import { AidePanneau } from './layout/aide-panneau/aide-panneau';
import { BarreLaterale } from './layout/barre-laterale/barre-laterale';
import { NotificationsMenu } from './layout/notifications-menu/notifications-menu';
import { VisiteGuidee } from './layout/visite-guidee/visite-guidee';
import { Icone } from './shared/icone/icone';
import { Toasts } from './shared/toasts/toasts';

/**
 * Coquille de l'application :
 * - utilisateur connecté → barre latérale de navigation + barre du haut (notifications) ;
 * - visiteur (carte publique, connexion, inscription) → en-tête public simple.
 */
@Component({
  imports: [RouterOutlet, RouterLink, RouterLinkActive, BarreLaterale, NotificationsMenu, Icone, Toasts, AidePanneau, VisiteGuidee],
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
})
export class App {
  readonly authService = inject(AuthService);
  /** Aide en ligne : bouton « ? » (aide contextuelle) et visite guidée. */
  readonly aide = inject(AideService);

  /** Petit écran : barre latérale ouverte par-dessus le contenu. */
  readonly menuOuvert = signal(false);

  constructor() {
    // Une navigation referme le menu sur petit écran.
    inject(Router)
      .events.pipe(
        filter((e) => e instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.menuOuvert.set(false));
  }
}
