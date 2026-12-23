import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-admin-finance',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="space-y-6">
      <div class="flex items-center justify-between">
        <h1 class="text-2xl font-bold text-[#102A43]">Transactions &amp; Host Settlements</h1>
        <a href="/api/v1/admin/transactions/export" class="qc-btn-secondary text-xs">Download CSV Report</a>
      </div>

      <div class="qc-card overflow-x-auto">
        <div class="p-4 border-b border-[#E4E7EC] font-bold text-sm">Host Settlements</div>
        <table class="qc-table">
          <thead><tr><th>Settlement #</th><th>Host</th><th>Gross</th><th>Commission</th><th>Net Payout</th><th>Status</th><th>Action</th></tr></thead>
          <tbody>
            @for (s of settlements(); track s.id) {
              <tr>
                <td class="font-mono text-xs font-semibold">{{ s.settlement_number }}</td>
                <td class="text-xs">{{ s.host_name }} ({{ s.business_name }})</td>
                <td class="text-xs">{{ fmt.inr(s.gross_amount_paise) }}</td>
                <td class="text-xs">{{ fmt.inr(s.commission_paise) }}</td>
                <td class="font-bold text-[#006B4F]">{{ fmt.inr(s.net_payout_paise) }}</td>
                <td><span [class]="fmt.statusBadgeClass(s.status)">{{ s.status }}</span></td>
                <td>
                  @if (s.status !== 'PAID') {
                    <button type="button" (click)="approveSettlement(s.id)" class="qc-btn-primary !py-1 !px-2.5 text-xs">Approve &amp; Pay</button>
                  } @else { <span class="font-mono text-[11px] text-[#667085]">{{ s.payout_reference }}</span> }
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>

      <div class="qc-card overflow-x-auto">
        <div class="p-4 border-b border-[#E4E7EC] font-bold text-sm">Recent Platform Transactions</div>
        <table class="qc-table">
          <thead><tr><th>Payment Ref</th><th>Customer</th><th>Station</th><th>Energy</th><th>Gross</th><th>Comm (10%)</th><th>Host Share</th><th>Status</th></tr></thead>
          <tbody>
            @for (t of transactions(); track t.id) {
              <tr>
                <td class="font-mono text-xs">{{ t.payment_reference }}</td>
                <td class="text-xs">{{ t.customer_name }}</td>
                <td class="text-xs">{{ t.station_name }}</td>
                <td class="text-xs">{{ fmt.kwh(t.energy_consumed_wh) }}</td>
                <td class="font-semibold">{{ fmt.inr(t.gross_amount_paise) }}</td>
                <td class="text-xs text-[#006B4F]">{{ fmt.inr(t.platform_commission_paise) }}</td>
                <td class="text-xs">{{ fmt.inr(t.host_settlement_paise) }}</td>
                <td><span [class]="fmt.statusBadgeClass(t.status)">{{ t.status }}</span></td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `
})
export class AdminFinanceComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly transactions = signal<any[]>([]);
  readonly settlements = signal<any[]>([]);
  ngOnInit(): void { this.load(); }
  load(): void {
    this.http.get<any[]>('/api/v1/admin/transactions').subscribe((t) => this.transactions.set(t));
    this.http.get<any[]>('/api/v1/admin/settlements').subscribe((s) => this.settlements.set(s));
  }
  approveSettlement(id: string): void {
    this.http.post(`/api/v1/admin/settlements/${id}/approve`, {}).subscribe(() => this.load());
  }
}
