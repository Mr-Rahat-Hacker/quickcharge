import { Injectable, inject, signal, computed } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { Observable, tap, catchError, of } from 'rxjs';

export interface AuthUser {
  id: string;
  email: string;
  mobileNumber: string;
  fullName: string;
  status: string;
  emailVerified: boolean;
  mobileVerified: boolean;
  preferredLanguage: string;
  roles: string[];
  permissions: string[];
  hostProfileId: string | null;
}

export interface AuthResponse {
  accessToken: string;
  expiresInSeconds: number;
  user: AuthUser;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  // Access token kept strictly in memory (refresh token is in HttpOnly cookie!)
  private readonly _accessToken = signal<string | null>(null);
  private readonly _user = signal<AuthUser | null>(null);
  private readonly _initialized = signal<boolean>(false);

  readonly user = this._user.asReadonly();
  readonly accessToken = this._accessToken.asReadonly();
  readonly initialized = this._initialized.asReadonly();
  readonly isAuthenticated = computed(() => this._user() !== null && this._accessToken() !== null);

  hasRole(role: string): boolean {
    return this._user()?.roles?.includes(role) ?? false;
  }

  hasAnyRole(roles: string[]): boolean {
    const userRoles = this._user()?.roles ?? [];
    return roles.some((r) => userRoles.includes(r));
  }

  initSession(): Observable<AuthResponse | null> {
    return this.http.post<AuthResponse>('/api/v1/auth/refresh', {}, { withCredentials: true }).pipe(
      tap((res) => {
        this._accessToken.set(res.accessToken);
        this._user.set(res.user);
        this._initialized.set(true);
      }),
      catchError(() => {
        this._accessToken.set(null);
        this._user.set(null);
        this._initialized.set(true);
        return of(null);
      })
    );
  }

  login(email: string, password: string): Observable<AuthResponse> {
    return this.http.post<AuthResponse>('/api/v1/auth/login', { email, password }, { withCredentials: true }).pipe(
      tap((res) => {
        this._accessToken.set(res.accessToken);
        this._user.set(res.user);
      })
    );
  }

  register(payload: {
    fullName: string;
    email: string;
    mobileNumber: string;
    password: string;
    applyAsHost: boolean;
  }): Observable<AuthResponse> {
    return this.http.post<AuthResponse>('/api/v1/auth/register', payload, { withCredentials: true }).pipe(
      tap((res) => {
        this._accessToken.set(res.accessToken);
        this._user.set(res.user);
      })
    );
  }

  refreshMe(): Observable<AuthUser> {
    return this.http.get<AuthUser>('/api/v1/auth/me').pipe(tap((u) => this._user.set(u)));
  }

  logout(): void {
    this.http.post('/api/v1/auth/logout', {}, { withCredentials: true }).subscribe({
      complete: () => this.clearAndRedirect(),
      error: () => this.clearAndRedirect()
    });
  }

  clearAndRedirect(): void {
    this._accessToken.set(null);
    this._user.set(null);
    this.router.navigate(['/']);
  }

  defaultRouteForUser(u: AuthUser | null): string {
    if (!u) return '/login';
    if (u.roles.includes('SUPER_ADMIN') || u.roles.includes('ADMIN') || u.roles.includes('FINANCE_EXECUTIVE') || u.roles.includes('SUPPORT_EXECUTIVE')) {
      return '/admin/dashboard';
    }
    if (u.roles.includes('FIELD_VERIFIER') || u.roles.includes('TECHNICIAN')) {
      return '/field/inspections';
    }
    if (u.roles.includes('CHARGING_HOST')) {
      return '/host/dashboard';
    }
    return '/driver/dashboard';
  }
}
