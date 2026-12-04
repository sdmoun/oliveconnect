import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { JournalImport } from '../../../core/models/import.model';
import { ImportService } from '../../../core/services/import.service';
import { messageErreurHttp } from '../../../core/utils/http-erreur';

@Component({
  imports: [CommonModule],
  selector: 'app-imports',
  styleUrl: './imports.scss',
  templateUrl: './imports.html',
})
export class Imports implements OnInit {
  private readonly importService = inject(ImportService);

  readonly journal = signal<JournalImport[]>([]);
  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.importService.dernierImport().subscribe({
      next: (journal) => this.journal.set(journal),
      error: (err) => this.erreur.set(messageErreurHttp(err, 'Impossible de charger le journal des imports.')),
    });
  }

  lancerImport(): void {
    this.erreur.set(null);
    this.enCours.set(true);
    this.importService.lancerImport().subscribe({
      next: (journal) => {
        this.enCours.set(false);
        this.journal.set(journal);
      },
      error: (err) => {
        this.enCours.set(false);
        this.erreur.set(messageErreurHttp(err, 'Impossible de lancer l’import.'));
      },
    });
  }
}
