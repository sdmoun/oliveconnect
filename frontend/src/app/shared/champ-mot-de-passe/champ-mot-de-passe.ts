import { Component, ElementRef, afterNextRender, inject, signal } from '@angular/core';

/**
 * Enveloppe un <input type="password"> projeté et ajoute un bouton « œil »
 * pour afficher/masquer le mot de passe. Le champ reste dans le formulaire du
 * parent (formControlName inchangé) : ce composant ne fait que basculer son
 * attribut type entre "password" et "text".
 *
 * Usage :
 *   <app-champ-mot-de-passe>
 *     <input type="password" formControlName="motDePasse" />
 *   </app-champ-mot-de-passe>
 *
 * L'œil natif de Microsoft Edge est masqué globalement (styles.scss, ::-ms-reveal)
 * pour ne pas afficher deux boutons.
 */
@Component({
  selector: 'app-champ-mot-de-passe',
  templateUrl: './champ-mot-de-passe.html',
  styleUrl: './champ-mot-de-passe.scss',
})
export class ChampMotDePasse {
  private readonly hote = inject<ElementRef<HTMLElement>>(ElementRef);
  private champ: HTMLInputElement | null = null;

  readonly visible = signal(false);

  constructor() {
    afterNextRender(() => {
      this.champ = this.hote.nativeElement.querySelector('input');
      if (this.champ) {
        // Styles en ligne : l'input est projeté (il appartient au template du
        // parent), donc hors de portée des styles encapsulés de ce composant.
        // Même cellule de grille que le bouton, et place réservée à droite
        // pour que le texte ne passe pas sous l'œil.
        this.champ.style.gridArea = '1 / 1';
        this.champ.style.paddingRight = '2.5rem';
      }
    });
  }

  basculer(): void {
    if (!this.champ) {
      return;
    }
    this.visible.update((v) => !v);
    this.champ.type = this.visible() ? 'text' : 'password';
    this.champ.focus();
  }
}
