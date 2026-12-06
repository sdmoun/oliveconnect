import { Component, inject } from '@angular/core';
import { ToastService } from '../../core/services/toast.service';

/** Zone d'affichage des messages éphémères, placée une seule fois dans app.html. */
@Component({
  selector: 'app-toasts',
  templateUrl: './toasts.html',
  styleUrl: './toasts.scss',
})
export class Toasts {
  readonly toastService = inject(ToastService);
}
