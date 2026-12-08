import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { BehaviorSubject, Observable, finalize, map } from 'rxjs';
import { environment } from '../../environments/environment';

interface ApiResponse<T> {
  data: T;
}

export interface AuthResult {
  token: string;
  refreshToken?: string;
  authenticated: boolean;
  requiresRole: boolean;
}

export type UserRole = 'ADMIN' | 'TEACHER' | 'STUDENT' | 'USER';

interface JwtClaims {
  scope?: unknown;
  userId?: unknown;
  exp?: number;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly apiUrl = environment.apiGatewayUrl;
  private readonly authState$ = new BehaviorSubject<boolean>(this.hasValidAccessToken());

  constructor() {
    if (localStorage.getItem('accessToken') && !this.hasValidAccessToken()) {
      this.clearSession();
    }
  }

  get authStateChanged(): Observable<boolean> {
    return this.authState$.asObservable();
  }

  loginAdmin(username: string, password: string): Observable<AuthResult> {
    return this.http.post<ApiResponse<AuthResult>>(`${this.apiUrl}/auth/admin/login`, { username, password })
      .pipe(map(response => response.data));
  }

  startGoogleLogin(): void {
    window.location.assign(`${this.apiUrl}/oauth2/authorization/google`);
  }

  handleGoogleCallback(): void {
    const fragment = new URLSearchParams(window.location.hash.slice(1));
    const token = fragment.get('token');
    const requiresRole = fragment.get('requiresRole') === 'true';
    history.replaceState(null, '', window.location.pathname);

    if (!token) {
      void this.router.navigate(['/login'], { queryParams: { error: 'google' } });
      return;
    }

    if (requiresRole) {
      localStorage.removeItem('accessToken');
      localStorage.removeItem('refreshToken');
      localStorage.setItem('pendingToken', token);
      void this.router.navigate(['/select-role']);
      return;
    }

    this.storeSession({ token, authenticated: true, requiresRole: false });
    void this.router.navigate([this.getHomeRoute() ?? '/login']);
  }

  setRole(role: 'USER' | 'TEACHER'): Observable<AuthResult> {
    const token = localStorage.getItem('pendingToken');
    const headers = new HttpHeaders({ Authorization: `Bearer ${token ?? ''}` });
    return this.http.post<ApiResponse<AuthResult>>(`${this.apiUrl}/auth/set-role`, { role }, { headers })
      .pipe(map(response => response.data));
  }

  storeSession(result: AuthResult): void {
    localStorage.removeItem('pendingToken');
    localStorage.setItem('accessToken', result.token);
    if (result.refreshToken) localStorage.setItem('refreshToken', result.refreshToken);
    else localStorage.removeItem('refreshToken');
    this.authState$.next(true);
  }

  logout(): void {
    const token = localStorage.getItem('accessToken');
    const headers = new HttpHeaders({ Authorization: `Bearer ${token ?? ''}` });
    this.http.post(`${this.apiUrl}/auth/logout`, { token }, { headers }).pipe(
      finalize(() => {
        this.clearSession();
        void this.router.navigate(['/login']);
      })
    ).subscribe({ error: () => undefined });
  }

  clearSession(): void {
    localStorage.removeItem('accessToken');
    localStorage.removeItem('refreshToken');
    localStorage.removeItem('pendingToken');
    this.authState$?.next(false);
  }

  isAuthenticated(): boolean {
    if (this.hasValidAccessToken()) return true;
    if (localStorage.getItem('accessToken')) {
      this.clearSession();
    }
    return false;
  }

  private hasValidAccessToken(): boolean {
    const token = localStorage.getItem('accessToken');
    if (!token) return false;
    const claims = this.getClaims();
    if (!claims) return false;
    if (typeof claims.exp === 'number' && claims.exp * 1000 < Date.now()) {
      return false;
    }
    return true;
  }

  hasPendingRole(): boolean {
    return localStorage.getItem('pendingToken') !== null;
  }

  getRole(): UserRole | null {
    const scope = this.getClaims()?.scope;
    if (typeof scope !== 'string' || !scope.startsWith('ROLE_')) return null;

    const role = scope.slice('ROLE_'.length);
    const roles: UserRole[] = ['ADMIN', 'TEACHER', 'STUDENT', 'USER'];
    return roles.find(knownRole => knownRole === role) ?? null;
  }

  getUserId(): string | null {
    const userId = this.getClaims()?.userId;
    return typeof userId === 'string' && userId.length > 0 ? userId : null;
  }

  getHomeRoute(): string | null {
    switch (this.getRole()) {
      case 'ADMIN':
        return '/admin/dashboard';
      case 'TEACHER':
        return '/teacher/dashboard';
      case 'STUDENT':
      case 'USER':
        return '/courses';
      default:
        return null;
    }
  }

  private getClaims(): JwtClaims | null {
    const payload = localStorage.getItem('accessToken')?.split('.')[1];
    if (!payload) return null;

    try {
      const base64 = payload.replace(/-/g, '+').replace(/_/g, '/');
      return JSON.parse(atob(base64.padEnd(Math.ceil(base64.length / 4) * 4, '='))) as JwtClaims;
    } catch {
      return null;
    }
  }
}
