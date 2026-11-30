import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { AppNotification } from '../../core/models/notification.model';
import { NotificationService } from '../../core/services/notification.service';
import { messageErreurHttp } from '../../core/utils/http-erreur';

@Component({
  imports: [CommonModule],
  selector: 'app-notifications-menu',
  styleUrl: './notifications-menu.scss',
  templateUrl: './notifications-menu.html',
})
export class NotificationsMenu implements OnInit {
  readonly ouvert = signal(false);
  readonly notifications = signal<AppNotification[]>([]);
  readonly nonLues = signal(0);
  readonly erreur = signal<string | null>(null);

  constructor(private readonly notificationService: NotificationService) {}

  ngOnInit(): void {
    this.rafraichirCompteur();
  }

  basculer(): void {
    this.ouvert.set(!this.ouvert());
    if (this.ouvert()) {
      this.notificationService.mesNotifications().subscribe((notifications) => {
        this.notifications.set(notifications);
      });
    }
  }

  marquerLue(notification: AppNotification): void {
    if (notification.lue) {
      return;
    }
    this.erreur.set(null);
    this.notificationService.marquerLue(notification.id).subscribe({
      next: () => {
        this.notifications.update((liste) =>
          liste.map((n) => (n.id === notification.id ? { ...n, lue: true } : n)),
        );
        this.rafraichirCompteur();
      },
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de marquer cette notification comme lue.')),
    });
  }

  private rafraichirCompteur(): void {
    this.notificationService.compterNonLues().subscribe((reponse) => {
      this.nonLues.set(reponse.nonLues);
    });
  }
}
