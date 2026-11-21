import { Component } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { NotificationsMenu } from '../notifications-menu/notifications-menu';

@Component({
  imports: [RouterLink, RouterLinkActive, NotificationsMenu],
  selector: 'app-navbar',
  styleUrl: './navbar.scss',
  templateUrl: './navbar.html',
})
export class Navbar {
  constructor(readonly authService: AuthService) {}

  deconnexion(): void {
    this.authService.logout();
  }
}
