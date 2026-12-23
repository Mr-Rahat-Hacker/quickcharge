import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { AuthService } from '../../core/auth.service';

@Component({
  selector: 'qc-driver-portal',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <div class="min-h-screen flex bg-[#F5F7F9]">
      <aside class="hidden md:flex w-60 shrink-0 flex-col border-r border-[#E4E7EC] bg-white">
        <a routerLink="/" class="flex items-center gap-2.5 h-16 px-5 border-b border-[#E4E7EC]">
          <img src="/assets/quickcharge-logo.svg" alt="QuickCharge" class="h-8 w-8" />
          <div>
            <span class="block text-sm font-bold text-[#102A43]">QuickCharge</span>
            <span class="block text-[10px] font-semibold uppercase text-[#006B4F]">EV Driver Portal</span>
          </div>
        </a>
        <nav class="flex-1 p-3 space-y-1 text-sm font-medium text-[#344054]">
          @for (item of nav; track item.path) {
            <a [routerLink]="item.path" routerLinkActive="bg-[#E8F4F0] text-[#006B4F] font-semibold"
               class="block rounded-lg px-3 py-2 hover:bg-[#F5F7F9] transition">
              {{ item.label }}
            </a>
          }
          <div class="pt-4 mt-4 border-t border-[#E4E7EC]">
            <a routerLink="/host/onboarding" class="block rounded-lg px-3 py-2 text-xs font-semibold text-[#006B4F] hover:bg-[#E8F4F0]">
              + Become a Host
            </a>
            @if (auth.hasRole('CHARGING_HOST')) {
              <a routerLink="/host/dashboard" class="block rounded-lg px-3 py-2 text-xs font-semibold text-[#102A43] hover:bg-[#F5F7F9]">
                Switch to Host Portal
              </a>
            }
            @if (auth.hasAnyRole(['ADMIN','SUPER_ADMIN'])) {
              <a routerLink="/admin/dashboard" class="block rounded-lg px-3 py-2 text-xs font-semibold text-[#102A43] hover:bg-[#F5F7F9]">
                Admin ERP Portal
              </a>
            }
          </div>
        </nav>
        <div class="p-4 border-t border-[#E4E7EC] text-xs">
          <div class="font-semibold text-[#102A43] truncate">{{ auth.user()?.fullName }}</div>
          <div class="text-[#667085] truncate mb-2">{{ auth.user()?.email }}</div>
          <button type="button" (click)="auth.logout()" class="qc-btn-secondary w-full !py-1.5 text-xs">Logout</button>
        </div>
      </aside>

      <div class="flex-1 flex flex-col min-w-0">
        <header class="h-16 bg-white border-b border-[#E4E7EC] px-4 sm:px-6 flex items-center justify-between">
          <div class="flex items-center gap-3">
            <a routerLink="/" class="md:hidden font-bold text-[#006B4F]">QuickCharge</a>
            <span class="hidden sm:inline text-sm text-[#475467]">Welcome back, <strong class="text-[#102A43]">{{ auth.user()?.fullName }}</strong></span>
          </div>
          <div class="flex items-center gap-2 text-xs">
            <a routerLink="/find-charger" class="qc-btn-primary !py-1.5 !px-3 text-xs">Find Charger</a>
            <button type="button" (click)="auth.logout()" class="md:hidden qc-btn-secondary !py-1.5 !px-3 text-xs">Logout</button>
          </div>
        </header>
        <main class="flex-1 p-4 sm:p-6 overflow-x-hidden">
          <router-outlet />
        </main>
      </div>
    </div>
  `
})
export class DriverPortalComponent {
  readonly auth = inject(AuthService);
  readonly nav = [
    { path: '/driver/dashboard', label: 'Dashboard' },
    { path: '/driver/map', label: 'Find on Map' },
    { path: '/driver/vehicles', label: 'My Vehicles' },
    { path: '/driver/bookings', label: 'Bookings & QR' },
    { path: '/driver/charging', label: 'Live Charging' },
    { path: '/driver/history', label: 'Charging History' },
    { path: '/driver/payments', label: 'Payments & Invoices' },
    { path: '/driver/favourites', label: 'Favourites' },
    { path: '/driver/notifications', label: 'Notifications' },
    { path: '/driver/support', label: 'Support' },
    { path: '/driver/profile', label: 'Profile' }
  ];
}
