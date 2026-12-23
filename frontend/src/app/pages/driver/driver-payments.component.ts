import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-driver-payments',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="space-y-6">
      <h1 class="text-2xl font-bold text-[#102A43]">Payments &amp; PDF Invoices</h1>
      <div class="qc-card overflow-x-auto">
        <table class="qc-table">
          <thead><tr><th>Payment Ref</th><th>Station</th><th>Energy</th><th>Method</th><th>Amount</th><th>Status</th><th>Invoice</th></tr></thead>
          <tbody>
            @for (p of payments(); track p.id) {
              <tr>
                <td class="font-mono text-xs font-semibold">{{ p.payment_reference }}</td>
                <td><div class="font-medium">{{ p.station_name }}</div><div class="text-xs text-[#667085]">{{ fmt.istDateTime(p.paid_at) }}</div></td>
                <td>{{ fmt.kwh(p.energy_consumed_wh) }}</td>
                <td class="text-xs">{{ p.method }} ({{ p.provider }})</td>
                <td class="font-bold">{{ fmt.inr(p.gross_amount_paise) }}</td>
                <td><span [class]="fmt.statusBadgeClass(p.status)">{{ p.status }}</span></td>
                <td>
                  @if (p.invoice_id) {
                    <a [href]="'/api/v1/invoices/' + p.invoice_id + '/download'" target="_blank" class="qc-btn-secondary !py-1 !px-2.5 text-xs">Download PDF</a>
                  }
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `
})
export class DriverPaymentsComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly payments = signal<any[]>([]);
  ngOnInit(): void { this.http.get<any[]>('/api/v1/payments/history').subscribe((p) => this.payments.set(p)); }
}
