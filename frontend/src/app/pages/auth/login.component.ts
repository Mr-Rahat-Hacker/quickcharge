import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterModule } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { HeaderComponent } from '../../shared/header.component';

@Component({
  selector: 'qc-login',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, HeaderComponent],
  template: `
    <qc-header />
    <div class="min-h-[calc(100vh-4rem)] bg-[#F5F7F9] flex items-center justify-center p-4 py-12">
      <div class="w-full max-w-md qc-card p-8">
        <div class="flex items-center gap-2.5 mb-6">
          <img src="/assets/quickcharge-logo.svg" alt="QuickCharge" class="h-9 w-9" />
          <div>
            <h1 class="text-xl font-bold text-[#102A43]">Sign in to QuickCharge</h1>
            <p class="text-xs text-[#475467]">Access your driver, host, field, or ERP portal</p>
          </div>
        </div>

        @if (error()) {
          <div class="mb-4 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700">{{ error() }}</div>
        }

        <form (ngSubmit)="submit()" class="space-y-4">
          <div>
            <label class="qc-label" for="login-email">Email Address</label>
            <input id="login-email" type="email" class="qc-input" name="email" [(ngModel)]="email" required placeholder="you&#64;quickcharge.in" />
          </div>
          <div>
            <label class="qc-label" for="login-password">Password</label>
            <input id="login-password" type="password" class="qc-input" name="password" [(ngModel)]="password" required placeholder="Enter password" />
          </div>
          <button type="submit" [disabled]="busy()" class="qc-btn-primary w-full !py-2.5">
            {{ busy() ? 'Authenticating...' : 'Sign In' }}
          </button>
        </form>

        <p class="mt-4 text-center text-xs text-[#475467]">
          New to QuickCharge? <a routerLink="/register" class="font-semibold text-[#006B4F] hover:underline">Create an account</a>
        </p>

        <!-- Dev-only demo account helper (authenticates through real Spring Security backend) -->
        <div class="mt-6 border-t border-[#E4E7EC] pt-4">
          <div class="text-[11px] font-semibold uppercase tracking-wide text-[#667085] mb-2">Development Demo Accounts (Password: QuickCharge&#64;2026)</div>
          <div class="grid grid-cols-2 gap-1.5 text-[11px]">
            <button type="button" (click)="fill('driver@quickcharge.in')" class="rounded border border-[#E4E7EC] px-2 py-1.5 hover:bg-[#F5F7F9] text-left"><strong>Driver</strong><br>driver&#64;quickcharge.in</button>
            <button type="button" (click)="fill('host@quickcharge.in')" class="rounded border border-[#E4E7EC] px-2 py-1.5 hover:bg-[#F5F7F9] text-left"><strong>Host</strong><br>host&#64;quickcharge.in</button>
            <button type="button" (click)="fill('verifier@quickcharge.in')" class="rounded border border-[#E4E7EC] px-2 py-1.5 hover:bg-[#F5F7F9] text-left"><strong>Field Verifier</strong><br>verifier&#64;quickcharge.in</button>
            <button type="button" (click)="fill('admin@quickcharge.in')" class="rounded border border-[#E4E7EC] px-2 py-1.5 hover:bg-[#F5F7F9] text-left"><strong>Admin ERP</strong><br>admin&#64;quickcharge.in</button>
          </div>
        </div>
      </div>
    </div>
  `
})
export class LoginComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  email = '';
  password = '';
  readonly busy = signal(false);
  readonly error = signal('');

  fill(e: string): void {
    this.email = e;
    this.password = 'QuickCharge@2026';
  }

  submit(): void {
    this.busy.set(true);
    this.error.set('');
    this.auth.login(this.email, this.password).subscribe({
      next: (res) => {
        this.busy.set(false);
        this.router.navigate([this.auth.defaultRouteForUser(res.user)]);
      },
      error: (err) => {
        this.busy.set(false);
        this.error.set(err?.error?.message || 'Invalid email or password.');
      }
    });
  }
}
