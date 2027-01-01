import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

/** Réserve les pages au personnel de la banque (AGENT ou ADMIN) dont le mot de passe n'est plus provisoire. */
export const staffGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (!auth.isAuthenticated()) {
    return router.createUrlTree(['/login']);
  }
  const role = auth.role();
  if (role !== 'ADMIN' && role !== 'AGENT') {
    // Cette application est celle du personnel ; porteurs et commerçants ont leurs propres applications.
    auth.logout('role');
    return false;
  }
  if (auth.passwordChangeRequired()) {
    return router.createUrlTree(['/change-password']);
  }
  return true;
};

/** Pages réservées à l'administrateur (liste des utilisateurs, génération de la compensation…). */
export const adminGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.role() === 'ADMIN' ? true : router.createUrlTree(['/']);
};

/** Page de changement de mot de passe : accessible seulement une fois connecté. */
export const authenticatedGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.isAuthenticated() ? true : router.createUrlTree(['/login']);
};
