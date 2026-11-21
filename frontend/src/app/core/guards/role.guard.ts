import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { RoleUtilisateur } from '../models/enums';
import { AuthService } from '../services/auth.service';

export function roleGuard(rolesAutorises: RoleUtilisateur[]): CanActivateFn {
  return () => {
    const authService = inject(AuthService);
    const router = inject(Router);

    if (!authService.estConnecte()) {
      return router.createUrlTree(['/connexion']);
    }
    if (authService.hasAnyRole(rolesAutorises)) {
      return true;
    }
    return router.createUrlTree(['/accueil']);
  };
}
