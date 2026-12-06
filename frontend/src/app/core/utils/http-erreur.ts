import { HttpErrorResponse } from '@angular/common/http';

// 0 = requête jamais arrivée à un serveur (backend/proxy inatteignable, coupure réseau) ;
// 502/503/504 = le serveur en face du frontend (nginx) n'a pas pu joindre le backend. Dans
// les deux cas, le corps de la réponse (s'il y en a) ne vient jamais du backend applicatif —
// l'afficher comme un message métier (ex. "Email ou mot de passe incorrect") serait trompeur.
const CODES_SERVICE_INDISPONIBLE = [0, 502, 503, 504];
const MESSAGE_SERVICE_INDISPONIBLE = 'Service momentanément indisponible, réessayez dans une minute.';

/**
 * Message à afficher pour une erreur HTTP : le champ `message` de l'ErrorResponse
 * renvoyé par le backend (motif métier réel, ex. « La ressource X n'est pas
 * disponible le ... ») s'il est présent, sinon `messageParDefaut` (erreur réseau,
 * backend inatteignable, format de réponse inattendu).
 */
export function messageErreurHttp(erreur: unknown, messageParDefaut: string): string {
  if (erreur instanceof HttpErrorResponse) {
    if (CODES_SERVICE_INDISPONIBLE.includes(erreur.status)) {
      return MESSAGE_SERVICE_INDISPONIBLE;
    }
    const message = erreur.error?.message;
    if (typeof message === 'string' && message.trim().length > 0) {
      return message;
    }
  }
  return messageParDefaut;
}
