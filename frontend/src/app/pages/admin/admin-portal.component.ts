import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { AuthService } from '../../core/auth.service';

@Component({
  selector: 'qc-admin-portal',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <div class="min-h-screen flex bg-[#F5F7F9]">
      <aside class="hidden md:flex w-64 shrink-0 flex-col bg-[#102A43] text-slate-200 border-r border-slate-800">
        <a routerLink="/" class="flex items-center gap-2.5 h-16 px-5 border-b border-slate-700">
          <img src="/assets/quickcharge-logo.svg" alt="QuickCharge" class="h-8 w-8" />
          <div>
            <span class="block text-sm font-bold text-white">QuickCharge ERP</span>
            <span class="block text-[10px] font-semibold uppercase text-[#B7E34B]">Operations Command</span>
          </div>
        </a>
        <nav class="flex-1 p-3 space-y-1 text-sm">
          <a routerLink="/admin/dashboard" routerLinkActive="bg-[#006B4F] text-white font-semibold" class="block rounded-lg px-3 py-2 hover:bg-white/10">Executive Dashboard</a>
          <a routerLink="/admin/applications" routerLinkActive="bg-[#006B4F] text-white font-semibold" class="block rounded-lg px-3 py-2 hover:bg-white/10">Host Applications</a>
          <a routerLink="/admin/devices" routerLinkActive="bg-[#006B4F] text-white font-semibold" class="block rounded-lg px-3 py-2 hover:bg-white/10">Charger Devices &amp; IoT</a>
          <a routerLink="/admin/transactions" routerLinkActive="bg-[#006B4F] text-white font-semibold" class="block rounded-lg px-3 py-2 hover:bg-white/10">Transactions &amp; Settlements</a>
          <a routerLink="/admin/users" routerLinkActive="bg-[#006B4F] text-white font-semibold" class="block rounded-lg px-3 py-2 hover:bg-white/10">Users &amp; Hosts</a>
          <a routerLink="/admin/audit" routerLinkActive="bg-[#006B4F] text-white font-semibold" class="block rounded-lg px-3 py-2 hover:bg-white/10">Anomalies, Disputes &amp; Audit</a>
          <div class="pt-4 mt-4 border-t border-slate-700 space-y-1">
            <a routerLink="/field/inspections" class="block rounded-lg px-3 py-2 text-xs text-slate-300 hover:bg-white/10">Field Inspections Portal</a>
            <a href="/simulator/" target="_blank" class="block rounded-lg px-3 py-2 text-xs text-[#B7E34B] hover:bg-white/10">Virtual Device Simulator &nearr;</a>
            <a href="/swagger-ui.html" target="_blank" class="block rounded-lg px-3 py-2 text-xs text-slate-300 hover:bg-white/10">OpenAPI Swagger &nearr;</a>
          </div>
        </nav>
        <div class="p-4 border-t border-slate-700 text-xs">
          <div class="font-semibold text-white truncate">{{ auth.user()?.fullName }}</div>
          <div class="text-slate-400 truncate mb-2">{{ auth.user()?.roles?.join(', ') }}</div>
          <button type="button" (click)="auth.logout()" class="w-full rounded-lg border border-slate-600 py-1.5 hover:bg-white/10">Logout</button>
        </div>
      </aside>
      <div class="flex-1 flex flex-col min-w-0">
        <header class="h-16 bg-white border-b border-[#E4E7EC] px-6 flex items-center justify-between">
          <div class="text-sm font-semibold text-[#102A43]">Administration ERP · Pune Network</div>
          <a href="/api/v1/admin/transactions/export" class="qc-btn-secondary !py-1.5 !px-3 text-xs">Export Transactions CSV</a>
        </header>
        <main class="flex-1 p-6 overflow-x-hidden"><router-outlet /></main>
      </div>
    </div>
  `
})
export class AdminPortalComponent {
  readonly auth = inject(AuthService);
}
