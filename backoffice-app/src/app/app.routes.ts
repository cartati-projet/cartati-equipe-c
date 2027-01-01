import { Routes } from '@angular/router';
import { adminGuard, authenticatedGuard, staffGuard } from './core/guards';

export const routes: Routes = [
  { path: 'login', loadComponent: () => import('./pages/login').then((m) => m.LoginPage) },
  {
    path: 'change-password',
    canActivate: [authenticatedGuard],
    loadComponent: () => import('./pages/change-password').then((m) => m.ChangePasswordPage),
  },
  {
    path: '',
    canActivate: [staffGuard],
    loadComponent: () => import('./shared/shell').then((m) => m.Shell),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'porteurs' },
      { path: 'porteurs', loadComponent: () => import('./pages/holders').then((m) => m.HoldersPage) },
      { path: 'porteurs/:id', loadComponent: () => import('./pages/holder-detail').then((m) => m.HolderDetailPage) },
      { path: 'nouveau-client', loadComponent: () => import('./pages/new-client').then((m) => m.NewClientPage) },
      {
        path: 'utilisateurs',
        canActivate: [adminGuard],
        loadComponent: () => import('./pages/users').then((m) => m.UsersPage),
      },
      { path: 'switch', loadComponent: () => import('./pages/switch').then((m) => m.SwitchPage) },
      { path: 'compensation', loadComponent: () => import('./pages/clearing').then((m) => m.ClearingPage) },
      { path: 'reconciliation', loadComponent: () => import('./pages/reconciliation').then((m) => m.ReconciliationPage) },
    ],
  },
  { path: '**', redirectTo: '' },
];
