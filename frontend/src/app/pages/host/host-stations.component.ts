import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-host-stations',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="space-y-6">
      <h1 class="text-2xl font-bold text-[#102A43]">My Charging Stations &amp; Tariff Control</h1>
      <div class="grid gap-4 md:grid-cols-2">
        @for (s of stations(); track s.id) {
          <div class="qc-card p-5 space-y-3">
            <div class="flex items-start justify-between">
              <div>
                <h3 class="font-bold text-[#102A43]">{{ s.name }}</h3>
                <p class="text-xs text-[#475467]">{{ s.station_code }} · {{ s.area }}, {{ s.city }}</p>
              </div>
              <span [class]="fmt.statusBadgeClass(s.device_status || s.status)">{{ s.device_status || s.status }}</span>
            </div>
            <div class="flex items-center justify-between text-xs bg-[#F5F7F9] rounded-lg p-3">
              <span>Current Tariff: <strong class="text-[#006B4F]">{{ fmt.inr(s.base_tariff_paise_per_kwh) }}/kWh</strong></span>
              <span>{{ s.available_ports }}/{{ s.total_ports }} ports free</span>
            </div>
            <div class="flex gap-2 items-center">
              <input type="number" step="0.5" class="qc-input !py-1.5 text-xs w-32" [(ngModel)]="tariffInputs[s.id]" placeholder="INR/kWh" />
              <button type="button" (click)="updateTariff(s)" class="qc-btn-primary !py-1.5 !px-3 text-xs">Update Tariff</button>
            </div>
          </div>
        }
      </div>
      @if (apps().length) {
        <div class="qc-card p-5">
          <h2 class="font-bold text-[#102A43] mb-3">My Onboarding Applications</h2>
          <table class="qc-table">
            <thead><tr><th>App #</th><th>Business</th><th>Type</th><th>Status</th></tr></thead>
            <tbody>
              @for (a of apps(); track a.id) {
                <tr>
                  <td class="font-mono text-xs">{{ a.application_number }}</td>
                  <td>{{ a.business_name || a.applicant_name }}</td>
                  <td class="text-xs">{{ a.onboarding_type }}</td>
                  <td><span [class]="fmt.statusBadgeClass(a.status)">{{ a.status }}</span></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }
    </div>
  `
})
export class HostStationsComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly stations = signal<any[]>([]);
  readonly apps = signal<any[]>([]);
  tariffInputs: Record<string, number> = {};

  ngOnInit(): void { this.load(); }
  load(): void {
    this.http.get<any[]>('/api/v1/hosts/stations').subscribe((st) => {
      this.stations.set(st);
      for (const s of st) this.tariffInputs[s.id] = s.base_tariff_paise_per_kwh / 100;
    });
    this.http.get<any[]>('/api/v1/hosts/applications/me').subscribe((a) => this.apps.set(a));
  }
  updateTariff(s: any): void {
    const val = Math.round((this.tariffInputs[s.id] || 15) * 100);
    this.http.put(`/api/v1/hosts/stations/${s.id}/tariff`, { baseTariffPaisePerKwh: val, parkingFeePaise: s.parking_fee_paise }).subscribe(() => this.load());
  }
}
