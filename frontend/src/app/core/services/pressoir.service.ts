import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { CreateReceptionRequest, Pressoir, ReceptionPressoir } from '../models/pressoir.model';

@Injectable({ providedIn: 'root' })
export class PressoirService {
  private readonly baseUrl = `${environment.apiUrl}/pressoirs`;

  constructor(private readonly http: HttpClient) {}

  findAll(): Observable<Pressoir[]> {
    return this.http.get<Pressoir[]>(this.baseUrl);
  }

  findById(id: string): Observable<Pressoir> {
    return this.http.get<Pressoir>(`${this.baseUrl}/${id}`);
  }

  receptionsDuPressoir(pressoirId: string): Observable<ReceptionPressoir[]> {
    return this.http.get<ReceptionPressoir[]>(`${this.baseUrl}/${pressoirId}/receptions`);
  }

  enregistrerReception(pressoirId: string, request: CreateReceptionRequest): Observable<ReceptionPressoir> {
    return this.http.post<ReceptionPressoir>(`${this.baseUrl}/${pressoirId}/receptions`, request);
  }
}
