import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-host-earnings',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="space-y-6">
      <div class="flex flex-wrap items-center justify-between gap-4">
        <h1 class="text-2xl font-bold text-[#102A43]">Host Earnings &amp; Settlements</h1>
        <button type="button" (click)="requestSettlement()" class="qc-btn-primary">Request Settlement Payout</button>
      </div>
      @if (msg()) { <div class="rounded-lg bg-[#E8F4F0] p-3 text-xs font-semibold text-[#006B4F]">{{ msg() }}</div> }

      <div class="qc-card overflow-x-auto">
        <div class="p-4 border-b border-[#E4E7EC] font-bold text-sm text-[#102A43]">Settlement History</div>
        <table class="qc-table">
          <thead><tr><th>Settlement #</th><th>Gross</th><th>Commission</th><th>Net Payout</th><th>UTR Ref</th><th>Status</th></tr></thead>
          <tbody>
            @for (st of settlements(); track st.id) {
              <tr>
                <td class="font-mono text-xs font-semibold">{{ st.settlement_number }}</td>
                <td>{{ fmt.inr(st.gross_amount_paise) }}</td>
                <td class="text-[#667085]">{{ fmt.inr(st.commission_paise) }}</td>
                <td class="font-bold text-[#006B4F]">{{ fmt.inr(st.net_payout_paise) }}</td>
                <td class="font-mono text-xs">{{ st.payout_reference || 'Pending' }}</td>
                <td><span [class]="fmt.statusBadgeClass(st.status)">{{ st.status }}</span></td>
              </tr>
            }
          </tbody>
        </table>
      </div>

      <div class="qc-card overflow-x-auto">
        <div class="p-4 border-b border-[#E4E7EC] font-bold text-sm text-[#102A43]">Session Earnings Ledger</div>
        <table class="qc-table">
          <thead><tr><th>Session</th><th>Station</th><th>Energy</th><th>Gross</th><th>Commission</th><th>Net Earning</th><th>Status</th></tr></thead>
          <tbody>
            @for (e of earnings(); track e.id) {
              <tr>
                <td class="font-mono text-xs">{{ e.session_reference }}</td>
                <td class="text-xs">{{ e.station_name }}</td>
                <td class="text-xs">{{ fmt.kwh(e.energy_consumed_wh) }}</td>
                <td class="text-xs">{{ fmt.inr(e.gross_amount_paise) }}</td>
                <td class="text-xs">{{ fmt.inr(e.commission_paise) }}</td>
                <td class="font-bold text-[#006B4F]">{{ fmt.inr(e.net_earning_paise) }}</td>
                <td><span [class]="fmt.statusBadgeClass(e.status)">{{ e.status }}</span></td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `
})
export class HostEarningsComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly earnings = signal<any[]>([]);
  readonly settlements = signal<any[]>([]);
  readonly msg = signal('');

  ngOnInit(): void { this.load(); }
  load(): void {
    this.http.get<any[]>('/api/v1/hosts/earnings').subscribe((e) => this.earnings.set(e));
    this.http.get<any[]>('/api/v1/hosts/settlements').subscribe((s) => this.settlements.set(s));
  }
  requestSettlement(): void {
    this.http.post<any>('/api/v1/hosts/settlements/request', {}).subscribe({
      next: (r) => { this.msg.set(`Settlement request ${r.settlementNumber} created for ${this.fmt.inr(r.netPayoutPaise)}.`); this.load(); },
      error: (err) => this.msg.set(err?.error?.message || 'No pending earnings available.')
    });
  }
}
