import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { JournalImport } from '../models/import.model';

@Injectable({ providedIn: 'root' })
export class ImportService {
  private readonly baseUrl = `${environment.apiUrl}/donnees-externes`;

  constructor(private readonly http: HttpClient) {}

  dernierImport(): Observable<JournalImport[]> {
    return this.http.get<JournalImport[]>(`${this.baseUrl}/imports`);
  }

  lancerImport(): Observable<JournalImport[]> {
    return this.http.post<JournalImport[]>(`${this.baseUrl}/importer`, {});
  }
}
