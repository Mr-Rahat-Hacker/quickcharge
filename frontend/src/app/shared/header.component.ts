import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { AuthService } from '../core/auth.service';

@Component({
  selector: 'qc-header',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <header class="sticky top-0 z-40 border-b border-[#E4E7EC] bg-white/95 backdrop-blur">
      <div class="qc-container flex h-16 items-center justify-between gap-4">
        <a routerLink="/" class="flex items-center gap-2.5 shrink-0">
          <img src="/assets/quickcharge-logo.svg" alt="QuickCharge" class="h-9 w-9" />
          <div class="leading-tight">
            <span class="block font-bold tracking-tight text-[#102A43] text-lg">QuickCharge</span>
            <span class="hidden sm:block text-[10px] font-medium uppercase tracking-wider text-[#006B4F]">Smart EV Network</span>
          </div>
        </a>

        <nav class="hidden lg:flex items-center gap-6 text-sm font-medium text-[#344054]">
          <a routerLink="/find-charger" routerLinkActive="text-[#006B4F] font-semibold" class="hover:text-[#006B4F] transition">Find a Charger</a>
          <a routerLink="/become-a-host" routerLinkActive="text-[#006B4F] font-semibold" class="hover:text-[#006B4F] transition">Become a Host</a>
          <a routerLink="/charging-solutions" routerLinkActive="text-[#006B4F] font-semibold" class="hover:text-[#006B4F] transition">Charging Solutions</a>
          <a routerLink="/business" routerLinkActive="text-[#006B4F] font-semibold" class="hover:text-[#006B4F] transition">For Business</a>
          <a routerLink="/about" routerLinkActive="text-[#006B4F] font-semibold" class="hover:text-[#006B4F] transition">About Us</a>
          <a routerLink="/support" routerLinkActive="text-[#006B4F] font-semibold" class="hover:text-[#006B4F] transition">Support</a>
        </nav>

        <div class="flex items-center gap-2.5">
          @if (auth.isAuthenticated()) {
            <a [routerLink]="auth.defaultRouteForUser(auth.user())" class="qc-btn-secondary !py-2 !px-3.5 text-xs">
              Dashboard
            </a>
            <button type="button" (click)="auth.logout()" class="qc-btn-primary !py-2 !px-3.5 text-xs !bg-[#102A43] hover:!bg-[#1E3A5F]">
              Logout
            </button>
          } @else {
            <a routerLink="/login" class="hidden sm:inline-flex px-3 py-2 text-sm font-semibold text-[#182230] hover:text-[#006B4F] transition">Login</a>
            <a routerLink="/register" class="qc-btn-primary !py-2 !px-4 text-sm">Register</a>
          }
          <button type="button" class="lg:hidden rounded-lg border border-[#E4E7EC] p-2 text-[#182230]" (click)="mobileOpen.set(!mobileOpen())" aria-label="Toggle Menu">
            <svg class="h-5 w-5" fill="none" stroke="currentColor" stroke-width="2" viewBox="0 0 24 24">
              <path stroke-linecap="round" stroke-linejoin="round" d="M4 6h16M4 12h16M4 18h16"/>
            </svg>
          </button>
        </div>
      </div>

      @if (mobileOpen()) {
        <div class="border-t border-[#E4E7EC] bg-white px-4 py-3 lg:hidden space-y-2 text-sm font-medium">
          <a (click)="mobileOpen.set(false)" routerLink="/find-charger" class="block py-2 text-[#182230]">Find a Charger</a>
          <a (click)="mobileOpen.set(false)" routerLink="/become-a-host" class="block py-2 text-[#182230]">Become a Host</a>
          <a (click)="mobileOpen.set(false)" routerLink="/charging-solutions" class="block py-2 text-[#182230]">Charging Solutions</a>
          <a (click)="mobileOpen.set(false)" routerLink="/business" class="block py-2 text-[#182230]">For Business</a>
          <a (click)="mobileOpen.set(false)" routerLink="/about" class="block py-2 text-[#182230]">About Us</a>
          <a (click)="mobileOpen.set(false)" routerLink="/support" class="block py-2 text-[#182230]">Support</a>
          @if (!auth.isAuthenticated()) {
            <a (click)="mobileOpen.set(false)" routerLink="/login" class="block py-2 font-semibold text-[#006B4F]">Login</a>
          }
        </div>
      }
    </header>
  `
})
export class HeaderComponent {
  readonly auth = inject(AuthService);
  readonly mobileOpen = signal(false);
}
