import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AppNotification } from '../models/notification.model';

@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly baseUrl = `${environment.apiUrl}/notifications`;

  constructor(private readonly http: HttpClient) {}

  mesNotifications(): Observable<AppNotification[]> {
    return this.http.get<AppNotification[]>(this.baseUrl);
  }

  compterNonLues(): Observable<{ nonLues: number }> {
    return this.http.get<{ nonLues: number }>(`${this.baseUrl}/non-lues/count`);
  }

  /** Ouverture du panneau : toutes les notifications de l'utilisateur connecté passent à « lue ». */
  marquerToutesLues(): Observable<{ modifiees: number }> {
    return this.http.patch<{ modifiees: number }>(`${this.baseUrl}/lues`, {});
  }

  marquerLue(id: string): Observable<AppNotification> {
    return this.http.patch<AppNotification>(`${this.baseUrl}/${id}/lue`, {});
  }
}
