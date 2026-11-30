import { HttpErrorResponse } from '@angular/common/http';

/**
 * Message à afficher pour une erreur HTTP : le champ `message` de l'ErrorResponse
 * renvoyé par le backend (motif métier réel, ex. « La ressource X n'est pas
 * disponible le ... ») s'il est présent, sinon `messageParDefaut` (erreur réseau,
 * backend inatteignable, format de réponse inattendu).
 */
export function messageErreurHttp(erreur: unknown, messageParDefaut: string): string {
  if (erreur instanceof HttpErrorResponse) {
    const message = erreur.error?.message;
    if (typeof message === 'string' && message.trim().length > 0) {
      return message;
    }
  }
  return messageParDefaut;
}
