import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

/** Réserve les pages au porteur connecté (rôle CLIENT) dont le mot de passe n'est plus provisoire. */
export const portalGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (!auth.isAuthenticated()) {
    return router.createUrlTree(['/login']);
  }
  if (auth.role() !== 'CLIENT') {
    // Cette application est celle des porteurs ; agents et administrateurs ont leurs propres outils.
    auth.logout('role');
    return false;
  }
  if (auth.passwordChangeRequired()) {
    return router.createUrlTree(['/change-password']);
  }
  return true;
};

/** Page de changement de mot de passe : accessible seulement une fois connecté. */
export const authenticatedGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.isAuthenticated() ? true : router.createUrlTree(['/login']);
};
