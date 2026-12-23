import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-admin-audit',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="space-y-6">
      <h1 class="text-2xl font-bold text-[#102A43]">Anomaly Review, Disputes &amp; Append-Only Audit Logs</h1>

      <div class="qc-card overflow-x-auto">
        <div class="p-4 border-b border-[#E4E7EC] font-bold text-sm">Anomaly Alerts (Manual Review Required — Not Classified as Proven Fraud)</div>
        <table class="qc-table">
          <thead><tr><th>Code</th><th>Type</th><th>Severity</th><th>Description</th><th>Status</th><th>Action</th></tr></thead>
          <tbody>
            @for (a of anomalies(); track a.id) {
              <tr>
                <td class="font-mono text-xs font-semibold">{{ a.alert_code }}</td>
                <td class="text-xs">{{ a.alert_type }}</td>
                <td><span [class]="a.severity === 'HIGH' ? 'qc-badge qc-badge-red' : 'qc-badge qc-badge-amber'">{{ a.severity }}</span></td>
                <td class="text-xs max-w-md">{{ a.description }}</td>
                <td><span [class]="fmt.statusBadgeClass(a.status)">{{ a.status }}</span></td>
                <td>
                  @if (a.status === 'OPEN_REVIEW') {
                    <button type="button" (click)="dismiss(a.id)" class="qc-btn-secondary !py-1 !px-2 text-xs">Mark Reviewed</button>
                  }
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>

      <div class="qc-card overflow-x-auto">
        <div class="p-4 border-b border-[#E4E7EC] font-bold text-sm">Open Disputes</div>
        <table class="qc-table">
          <thead><tr><th>Dispute #</th><th>Raised By</th><th>Type</th><th>Disputed Amt</th><th>Status</th></tr></thead>
          <tbody>
            @for (d of disputes(); track d.id) {
              <tr>
                <td class="font-mono text-xs font-semibold">{{ d.dispute_number }}</td>
                <td class="text-xs">{{ d.raised_by_name }}</td>
                <td class="text-xs">{{ d.dispute_type }}</td>
                <td class="font-semibold">{{ fmt.inr(d.amount_disputed_paise) }}</td>
                <td><span [class]="fmt.statusBadgeClass(d.status)">{{ d.status }}</span></td>
              </tr>
            }
          </tbody>
        </table>
      </div>

      <div class="qc-card overflow-x-auto">
        <div class="p-4 border-b border-[#E4E7EC] font-bold text-sm">Append-Only Audit Logs</div>
        <table class="qc-table">
          <thead><tr><th>Time (IST)</th><th>Actor</th><th>Action</th><th>Module</th><th>Summary</th></tr></thead>
          <tbody>
            @for (l of logs(); track l.id) {
              <tr>
                <td class="text-xs whitespace-nowrap">{{ fmt.istDateTime(l.created_at) }}</td>
                <td class="text-xs">{{ l.actor_email }}</td>
                <td class="font-mono text-xs font-semibold">{{ l.action }}</td>
                <td class="text-xs">{{ l.module }}</td>
                <td class="text-xs">{{ l.summary }}</td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `
})
export class AdminAuditComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly anomalies = signal<any[]>([]);
  readonly disputes = signal<any[]>([]);
  readonly logs = signal<any[]>([]);
  ngOnInit(): void { this.load(); }
  load(): void {
    this.http.get<any[]>('/api/v1/admin/anomalies').subscribe((a) => this.anomalies.set(a));
    this.http.get<any[]>('/api/v1/admin/disputes').subscribe((d) => this.disputes.set(d));
    this.http.get<any[]>('/api/v1/admin/audit-logs').subscribe((l) => this.logs.set(l));
  }
  dismiss(id: string): void {
    this.http.post(`/api/v1/admin/anomalies/${id}/review`, { status: 'RESOLVED', reviewNotes: 'Manually reviewed and closed.' })
      .subscribe(() => this.load());
  }
}
