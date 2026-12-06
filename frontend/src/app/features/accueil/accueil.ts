import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { Icone } from '../../shared/icone/icone';

@Component({
  imports: [RouterLink, Icone],
  selector: 'app-accueil',
  styleUrl: './accueil.scss',
  templateUrl: './accueil.html',
})
export class Accueil {
  constructor(readonly authService: AuthService) {}
}
