import { Routes } from '@angular/router';
import { authenticatedGuard, portalGuard } from './core/guards';

export const routes: Routes = [
  { path: 'login', loadComponent: () => import('./pages/login').then((m) => m.LoginPage) },
  {
    path: 'change-password',
    canActivate: [authenticatedGuard],
    loadComponent: () => import('./pages/change-password').then((m) => m.ChangePasswordPage),
  },
  {
    path: '',
    canActivate: [portalGuard],
    loadComponent: () => import('./shared/shell').then((m) => m.Shell),
    children: [
      { path: '', pathMatch: 'full', loadComponent: () => import('./pages/dashboard').then((m) => m.DashboardPage) },
      { path: 'cartes/:id', loadComponent: () => import('./pages/card-detail').then((m) => m.CardDetailPage) },
      {
        path: 'cartes-virtuelles/nouvelle',
        loadComponent: () => import('./pages/new-virtual-card').then((m) => m.NewVirtualCardPage),
      },
      { path: 'operations', loadComponent: () => import('./pages/operations').then((m) => m.OperationsPage) },
      { path: 'messages', loadComponent: () => import('./pages/messages').then((m) => m.MessagesPage) },
    ],
  },
  { path: '**', redirectTo: '' },
];
