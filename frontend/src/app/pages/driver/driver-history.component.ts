import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-driver-history',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <div class="space-y-6">
      <h1 class="text-2xl font-bold text-[#102A43]">Charging History</h1>
      <div class="qc-card overflow-x-auto">
        <table class="qc-table">
          <thead><tr><th>Session</th><th>Station</th><th>Energy</th><th>Tariff</th><th>Total</th><th>Status</th><th>Invoice</th></tr></thead>
          <tbody>
            @for (s of sessions(); track s.id) {
              <tr>
                <td><a [routerLink]="['/driver/charging', s.id]" class="font-mono text-xs font-semibold text-[#006B4F] hover:underline">{{ s.session_reference }}</a></td>
                <td><div class="font-medium">{{ s.station_name }}</div><div class="text-xs text-[#667085]">{{ fmt.istDateTime(s.started_at) }}</div></td>
                <td class="font-semibold">{{ fmt.kwh(s.energy_consumed_wh) }}</td>
                <td class="text-xs">{{ fmt.inr(s.agreed_tariff_paise_per_kwh) }}/kWh</td>
                <td class="font-bold">{{ fmt.inr(s.gross_amount_paise) }}</td>
                <td><span [class]="fmt.statusBadgeClass(s.status)">{{ s.status }}</span></td>
                <td>
                  @if (s.invoice_id) {
                    <a [href]="'/api/v1/invoices/' + s.invoice_id + '/download'" target="_blank" class="text-xs font-semibold text-[#006B4F] hover:underline">PDF</a>
                  } @else { <span class="text-xs text-[#667085]">—</span> }
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `
})
export class DriverHistoryComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly sessions = signal<any[]>([]);
  ngOnInit(): void { this.http.get<any[]>('/api/v1/charging/history').subscribe((s) => this.sessions.set(s)); }
}
