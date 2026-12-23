import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterModule } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { HeaderComponent } from '../../shared/header.component';

@Component({
  selector: 'qc-register',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, HeaderComponent],
  template: `
    <qc-header />
    <div class="min-h-[calc(100vh-4rem)] bg-[#F5F7F9] flex items-center justify-center p-4 py-12">
      <div class="w-full max-w-md qc-card p-8">
        <h1 class="text-xl font-bold text-[#102A43] mb-1">Create your QuickCharge Account</h1>
        <p class="text-xs text-[#475467] mb-6">Charge EVs across Pune or earn income by hosting a charging point.</p>

        @if (error()) {
          <div class="mb-4 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700">{{ error() }}</div>
        }

        <form (ngSubmit)="submit()" class="space-y-4">
          <div>
            <label class="qc-label">Full Name</label>
            <input class="qc-input" name="fullName" [(ngModel)]="fullName" required placeholder="e.g. Rohan Deshmukh" />
          </div>
          <div>
            <label class="qc-label">Email Address</label>
            <input type="email" class="qc-input" name="email" [(ngModel)]="email" required placeholder="rohan&#64;example.in" />
          </div>
          <div>
            <label class="qc-label">Mobile Number</label>
            <input class="qc-input" name="mobile" [(ngModel)]="mobileNumber" required placeholder="+9198XXXXXXXX" />
          </div>
          <div>
            <label class="qc-label">Password (min 8 characters)</label>
            <input type="password" class="qc-input" name="password" [(ngModel)]="password" required minlength="8" />
          </div>
          <label class="flex items-center gap-2 text-xs text-[#344054] cursor-pointer">
            <input type="checkbox" name="applyAsHost" [(ngModel)]="applyAsHost" class="accent-[#006B4F]" />
            I also want to register a parking space as a Charging Host
          </label>
          <button type="submit" [disabled]="busy()" class="qc-btn-primary w-full !py-2.5">
            {{ busy() ? 'Creating Account...' : 'Create Account' }}
          </button>
        </form>

        <p class="mt-4 text-center text-xs text-[#475467]">
          Already registered? <a routerLink="/login" class="font-semibold text-[#006B4F] hover:underline">Sign in</a>
        </p>
      </div>
    </div>
  `
})
export class RegisterComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  fullName = '';
  email = '';
  mobileNumber = '';
  password = '';
  applyAsHost = false;
  readonly busy = signal(false);
  readonly error = signal('');

  submit(): void {
    this.busy.set(true);
    this.error.set('');
    this.auth.register({
      fullName: this.fullName,
      email: this.email,
      mobileNumber: this.mobileNumber,
      password: this.password,
      applyAsHost: this.applyAsHost
    }).subscribe({
      next: () => {
        this.busy.set(false);
        this.router.navigate([this.applyAsHost ? '/host/onboarding' : '/driver/dashboard']);
      },
      error: (err) => {
        this.busy.set(false);
        this.error.set(err?.error?.message || 'Could not create account.');
      }
    });
  }
}
