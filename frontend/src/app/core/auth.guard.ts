import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService, UserRole } from './auth.service';

export const authGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.isAuthenticated() || inject(Router).parseUrl('/login');
};

export const roleGuard = (allowedRoles: UserRole[]): CanActivateFn => () => {
  const auth = inject(AuthService);
  const router = inject(Router);

  if (!auth.isAuthenticated()) return router.parseUrl('/login');
  const role = auth.getRole();
  if (role && allowedRoles.includes(role)) return true;

  return router.parseUrl(auth.getHomeRoute() ?? '/login');
};

export const homeGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);

  if (!auth.isAuthenticated()) return router.parseUrl('/login');
  return router.parseUrl(auth.getHomeRoute() ?? '/login');
};

export const pendingRoleGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.hasPendingRole() || inject(Router).parseUrl('/login');
};