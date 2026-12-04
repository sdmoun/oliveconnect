import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { DetailVerger } from '../models/donnee-externe.model';

@Injectable({ providedIn: 'root' })
export class DonneeExterneService {
  private readonly baseUrl = `${environment.apiUrl}/donnees-externes`;

  constructor(private readonly http: HttpClient) {}

  detailVerger(vergerId: string): Observable<DetailVerger> {
    return this.http.get<DetailVerger>(`${this.baseUrl}/verger/${vergerId}/detail`);
  }
}
