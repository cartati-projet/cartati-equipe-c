import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';
import { errorCode } from './errors';

/**
 * Ajoute le JWT aux appels /api/ et réagit aux refus du serveur :
 * 401 (jeton expiré ou invalide) -> retour à la connexion ; 403 PASSWORD_CHANGE_REQUIRED -> page de changement.
 * Le jeton n'est JAMAIS envoyé ailleurs que vers /api/ (même origine).
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const token = auth.token();
  const isApi = req.url.startsWith('/api/');
  const isLogin = req.url === '/api/auth/login';

  const request =
    isApi && token && !isLogin ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;

  return next(request).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && isApi && !isLogin) {
        if (error.status === 401) {
          auth.logout('expired');
        } else if (error.status === 403 && errorCode(error) === 'PASSWORD_CHANGE_REQUIRED') {
          void router.navigate(['/change-password']);
        }
      }
      return throwError(() => error);
    }),
  );
};
