import { Component, OnInit, OnDestroy, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-live-charging',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  template: `
    <div class="space-y-6">
      <div class="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 class="text-2xl font-bold text-[#102A43]">Live Smart Charging Session</h1>
          <p class="text-sm text-[#475467]">Simulated virtual EV charger telemetry with meter-based billing &amp; offline sync demo.</p>
        </div>
        @if (session()) {
          <span [class]="fmt.statusBadgeClass(session().status)">{{ session().status }} · {{ session().network_status }}</span>
        }
      </div>

      @if (!session()) {
        <div class="qc-card p-8 text-center space-y-3">
          <p class="text-sm text-[#475467]">Select an active or completed session from your bookings or history, or quick-start a simulated session.</p>
          <div class="flex justify-center gap-3">
            <a routerLink="/driver/bookings" class="qc-btn-primary">Go to Bookings</a>
            <a routerLink="/driver/history" class="qc-btn-secondary">Charging History</a>
          </div>
        </div>
      } @else {
        <div class="grid gap-6 lg:grid-cols-3">
          <!-- Telemetry Ring & Metrics -->
          <div class="qc-card p-6 text-center space-y-4">
            <div class="text-xs font-semibold uppercase tracking-wide text-[#475467]">{{ session().station_name }}</div>
            <div class="relative mx-auto flex h-44 w-44 items-center justify-center rounded-full border-[10px] border-[#E8F4F0]"
                 [style.borderTopColor]="session().status === 'CHARGING' ? '#006B4F' : '#102A43'">
              <div>
                <div class="text-3xl font-extrabold text-[#102A43]">{{ session().estimated_soc_current }}%</div>
                <div class="text-[11px] font-medium text-[#667085]">Est. Battery (Simulated)</div>
              </div>
            </div>
            <div class="text-xs text-[#667085]">
              Ref: <span class="font-mono font-semibold text-[#102A43]">{{ session().session_reference }}</span><br>
              Device: {{ session().device_code }} ({{ session().protocol }})
            </div>
            <div class="rounded-lg bg-[#102A43] p-4 text-white">
              <div class="text-xs text-slate-300">Running / Final Bill (Authoritative Backend)</div>
              <div class="text-2xl font-bold text-[#B7E34B] mt-1">{{ fmt.inr(session().gross_amount_paise) }}</div>
              <div class="text-[11px] text-slate-400 mt-1">
                Energy: {{ fmt.kwh(session().energy_consumed_wh) }} &middot; Rate: {{ fmt.inr(session().agreed_tariff_paise_per_kwh) }}/kWh
              </div>
            </div>

            <div class="flex flex-col gap-2">
              @if (session().status === 'CHARGING' || session().status === 'SYNC_PENDING') {
                @if (session().network_status === 'ONLINE') {
                  <button type="button" (click)="simulateOffline()" class="qc-btn-secondary w-full !py-2 text-xs">
                    Simulate Rural Network Drop
                  </button>
                } @else {
                  <button type="button" (click)="syncOffline()" class="qc-btn-navy w-full !py-2 text-xs">
                    Reconnect &amp; Sync Buffered Readings
                  </button>
                }
                <button type="button" (click)="stopSession()" class="qc-btn-primary w-full !bg-red-600 hover:!bg-red-700 !py-2.5 text-xs">
                  Stop Charging Session
                </button>
              } @else if (session().status === 'COMPLETED' && !session().payment_id) {
                <button type="button" (click)="showPayment.set(true)" class="qc-btn-primary w-full !py-2.5">
                  Complete Mock Payment ({{ fmt.inr(session().gross_amount_paise) }})
                </button>
              } @else if (session().invoice_id) {
                <a [href]="'/api/v1/invoices/' + session().invoice_id + '/download'" target="_blank" class="qc-btn-primary w-full !py-2.5">
                  Download PDF Invoice
                </a>
              }
            </div>
            @if (feedback()) {
              <div class="rounded-lg bg-[#E8F4F0] p-2.5 text-xs font-medium text-[#006B4F]">{{ feedback() }}</div>
            }
          </div>

          <!-- Electrical Metrics + Readings Table -->
          <div class="lg:col-span-2 space-y-6">
            <div class="grid grid-cols-2 sm:grid-cols-4 gap-3">
              <div class="qc-card p-4"><div class="text-xs text-[#667085]">Power</div><div class="text-lg font-bold text-[#102A43]">{{ fmt.kw(session().current_power_w) }}</div></div>
              <div class="qc-card p-4"><div class="text-xs text-[#667085]">Voltage</div><div class="text-lg font-bold text-[#102A43]">{{ session().current_voltage_v }} V</div></div>
              <div class="qc-card p-4"><div class="text-xs text-[#667085]">Current</div><div class="text-lg font-bold text-[#102A43]">{{ session().current_ampere_a }} A</div></div>
              <div class="qc-card p-4"><div class="text-xs text-[#667085]">Meter Total</div><div class="text-lg font-bold text-[#006B4F]">{{ (session().current_meter_wh / 1000).toFixed(2) }} kWh</div></div>
            </div>

            <div class="qc-card p-5">
              <h2 class="font-bold text-[#102A43] mb-3">Cumulative Meter Reading Audit Log</h2>
              <div class="overflow-x-auto max-h-80 overflow-y-auto">
                <table class="qc-table">
                  <thead><tr><th>Seq</th><th>Meter (Wh)</th><th>Delta</th><th>Power</th><th>Source</th><th>Valid</th></tr></thead>
                  <tbody>
                    @for (r of readings(); track r.id) {
                      <tr>
                        <td class="font-mono text-xs">#{{ r.sequence_number }}</td>
                        <td class="font-mono text-xs font-semibold">{{ r.meter_wh }}</td>
                        <td class="font-mono text-xs">+{{ r.delta_wh }} Wh</td>
                        <td class="text-xs">{{ fmt.kw(r.power_w) }}</td>
                        <td class="text-xs">{{ r.source }}</td>
                        <td><span [class]="r.is_valid ? 'qc-badge qc-badge-green' : 'qc-badge qc-badge-red'">{{ r.is_valid ? 'OK' : 'FLAG' }}</span></td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        </div>

        <!-- Mock Payment Modal -->
        @if (showPayment()) {
          <div class="fixed inset-0 z-50 bg-black/50 flex items-center justify-center p-4">
            <div class="qc-card p-6 max-w-md w-full space-y-4">
              <h3 class="text-lg font-bold text-[#102A43]">Mock Payment Checkout</h3>
              <p class="text-xs text-[#475467]">Safe development mode — no real money or card credentials collected.</p>
              <div class="rounded-lg bg-[#F5F7F9] p-4 text-xs space-y-1.5">
                <div class="flex justify-between"><span>Gross Bill</span><strong>{{ fmt.inr(session().gross_amount_paise) }}</strong></div>
                <div class="flex justify-between"><span>Platform Commission (10%)</span><span>{{ fmt.inr(session().platform_commission_paise) }}</span></div>
                <div class="flex justify-between"><span>Host Net Earning</span><span class="text-[#006B4F] font-semibold">{{ fmt.inr(session().host_settlement_paise) }}</span></div>
              </div>
              <div>
                <label class="qc-label">Select Payment Method</label>
                <select class="qc-input" [(ngModel)]="paymentMethod">
                  <option value="UPI">UPI (Mock)</option>
                  <option value="CREDIT_CARD">Credit Card (Mock)</option>
                  <option value="DEBIT_CARD">Debit Card (Mock)</option>
                  <option value="NET_BANKING">Net Banking (Mock)</option>
                  <option value="WALLET">QuickCharge Wallet (Mock)</option>
                </select>
              </div>
              <div class="flex gap-2">
                <button type="button" (click)="payNow()" [disabled]="payBusy()" class="qc-btn-primary flex-1">
                  {{ payBusy() ? 'Processing...' : 'Confirm Mock Payment' }}
                </button>
                <button type="button" (click)="showPayment.set(false)" class="qc-btn-secondary">Cancel</button>
              </div>
            </div>
          </div>
        }
      }
    </div>
  `
})
export class LiveChargingComponent implements OnInit, OnDestroy {
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute);
  readonly fmt = inject(FormatService);

  readonly session = signal<any>(null);
  readonly readings = signal<any[]>([]);
  readonly feedback = signal('');
  readonly showPayment = signal(false);
  readonly payBusy = signal(false);
  paymentMethod = 'UPI';

  private sessionId = '';
  private timer: any;

  ngOnInit(): void {
    this.sessionId = this.route.snapshot.paramMap.get('id') || '';
    if (this.sessionId) {
      this.refresh();
      this.timer = setInterval(() => this.refresh(), 4000);
    } else {
      this.http.get<any[]>('/api/v1/charging/history').subscribe((list) => {
        if (list?.length) {
          this.sessionId = list[0].id;
          this.refresh();
          this.timer = setInterval(() => this.refresh(), 4000);
        }
      });
    }
  }

  ngOnDestroy(): void { if (this.timer) clearInterval(this.timer); }

  refresh(): void {
    if (!this.sessionId) return;
    this.http.get<any>(`/api/v1/charging/${this.sessionId}`).subscribe((s) => this.session.set(s));
    this.http.get<any[]>(`/api/v1/charging/${this.sessionId}/readings`).subscribe((r) => this.readings.set(r));
  }

  simulateOffline(): void {
    this.http.post(`/api/v1/charging/${this.sessionId}/simulate-offline`, {}).subscribe(() => {
      this.feedback.set('Simulated rural network drop. Charger is now buffering meter readings locally.');
      this.refresh();
    });
  }

  syncOffline(): void {
    const s = this.session();
    const cur = Number(s.current_meter_wh || 0);
    const seq = this.readings().length + 1;
    const batch = [
      { eventId: `OFF-${s.session_reference}-${seq}`, sequenceNumber: seq, meterWh: cur + 450, powerW: 7200, voltageV: 229.5, currentA: 31.3, temperatureC: 35.8, estimatedSocPercent: Number(s.estimated_soc_current) + 1.2, recordedAt: new Date(Date.now() - 30000).toISOString() },
      { eventId: `OFF-${s.session_reference}-${seq + 1}`, sequenceNumber: seq + 1, meterWh: cur + 920, powerW: 7200, voltageV: 230.1, currentA: 31.2, temperatureC: 36.1, estimatedSocPercent: Number(s.estimated_soc_current) + 2.5, recordedAt: new Date().toISOString() }
    ];
    this.http.post<any>(`/api/v1/charging/${this.sessionId}/sync-offline`, { readings: batch }).subscribe((res) => {
      this.feedback.set(`Reconciled ${res.syncSummary?.accepted ?? 2} offline buffered readings! Zero duplicates.`);
      this.refresh();
    });
  }

  stopSession(): void {
    this.http.post(`/api/v1/charging/${this.sessionId}/stop`, { stopReason: 'USER_STOPPED' }).subscribe(() => {
      this.feedback.set('Session stopped & final meter bill calculated. Ready for mock payment.');
      this.refresh();
    });
  }

  payNow(): void {
    this.payBusy.set(true);
    this.http.post<any>('/api/v1/payments/orders', {
      sessionId: this.sessionId,
      method: this.paymentMethod,
      idempotencyKey: `ord-${this.sessionId}`
    }).subscribe({
      next: (order) => {
        this.http.post<any>('/api/v1/payments/verify', {
          orderId: order.orderId,
          providerPaymentId: `mock_${Date.now()}`,
          simulateFailure: false
        }).subscribe({
          next: (res) => {
            this.payBusy.set(false);
            this.showPayment.set(false);
            this.feedback.set(`Payment ${res.paymentReference} succeeded! Invoice ${res.invoiceNumber} ready.`);
            this.refresh();
          },
          error: () => this.payBusy.set(false)
        });
      },
      error: () => this.payBusy.set(false)
    });
  }
}
