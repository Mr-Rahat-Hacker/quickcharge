import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { AuthService } from '../../core/auth.service';

@Component({
  selector: 'qc-host-portal',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <div class="min-h-screen flex bg-[#F5F7F9]">
      <aside class="hidden md:flex w-60 shrink-0 flex-col border-r border-[#E4E7EC] bg-[#102A43] text-slate-200">
        <a routerLink="/" class="flex items-center gap-2.5 h-16 px-5 border-b border-slate-700">
          <img src="/assets/quickcharge-logo.svg" alt="QuickCharge" class="h-8 w-8" />
          <div>
            <span class="block text-sm font-bold text-white">QuickCharge</span>
            <span class="block text-[10px] font-semibold uppercase text-[#B7E34B]">Host Business Portal</span>
          </div>
        </a>
        <nav class="flex-1 p-3 space-y-1 text-sm">
          <a routerLink="/host/dashboard" routerLinkActive="bg-white/10 text-white font-semibold" class="block rounded-lg px-3 py-2 hover:bg-white/5">Dashboard</a>
          <a routerLink="/host/stations" routerLinkActive="bg-white/10 text-white font-semibold" class="block rounded-lg px-3 py-2 hover:bg-white/5">My Stations &amp; Pricing</a>
          <a routerLink="/host/earnings" routerLinkActive="bg-white/10 text-white font-semibold" class="block rounded-lg px-3 py-2 hover:bg-white/5">Earnings &amp; Settlements</a>
          <a routerLink="/host/onboarding" class="block rounded-lg px-3 py-2 text-[#B7E34B] font-semibold hover:bg-white/5">+ Add Property</a>
          <div class="pt-4 mt-4 border-t border-slate-700">
            <a routerLink="/driver/dashboard" class="block rounded-lg px-3 py-2 text-xs text-slate-300 hover:bg-white/5">Switch to Driver Portal</a>
          </div>
        </nav>
        <div class="p-4 border-t border-slate-700 text-xs">
          <div class="font-semibold text-white truncate">{{ auth.user()?.fullName }}</div>
          <button type="button" (click)="auth.logout()" class="mt-2 w-full rounded-lg border border-slate-600 py-1.5 text-xs hover:bg-white/10">Logout</button>
        </div>
      </aside>
      <div class="flex-1 flex flex-col min-w-0">
        <header class="h-16 bg-white border-b border-[#E4E7EC] px-6 flex items-center justify-between">
          <span class="text-sm font-semibold text-[#102A43]">Host Business Management</span>
          <a routerLink="/host/onboarding" class="qc-btn-primary !py-1.5 !px-3 text-xs">+ Register Station</a>
        </header>
        <main class="flex-1 p-6"><router-outlet /></main>
      </div>
    </div>
  `
})
export class HostPortalComponent {
  readonly auth = inject(AuthService);
}
