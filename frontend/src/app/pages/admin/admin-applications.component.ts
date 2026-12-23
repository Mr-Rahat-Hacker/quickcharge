import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-admin-applications',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="space-y-6">
      <h1 class="text-2xl font-bold text-[#102A43]">Host Onboarding Applications</h1>
      @if (msg()) { <div class="rounded-lg bg-[#E8F4F0] p-3 text-xs font-semibold text-[#006B4F]">{{ msg() }}</div> }
      <div class="qc-card overflow-x-auto">
        <table class="qc-table">
          <thead><tr><th>App #</th><th>Applicant / Business</th><th>Type</th><th>Category</th><th>Status</th><th>Actions</th></tr></thead>
          <tbody>
            @for (a of apps(); track a.id) {
              <tr>
                <td class="font-mono text-xs font-semibold">{{ a.application_number }}</td>
                <td><div class="font-semibold">{{ a.business_name || a.applicant_name }}</div><div class="text-xs text-[#667085]">{{ a.email }}</div></td>
                <td class="text-xs">{{ a.onboarding_type }}</td>
                <td class="text-xs">{{ a.business_category }}</td>
                <td><span [class]="fmt.statusBadgeClass(a.status)">{{ a.status }}</span></td>
                <td>
                  @if (a.status !== 'APPROVED' && a.status !== 'REJECTED') {
                    <div class="flex gap-1.5">
                      <button type="button" (click)="approve(a.id)" class="qc-btn-primary !py-1 !px-2.5 text-xs">Approve &amp; Activate</button>
                      <button type="button" (click)="reject(a.id)" class="qc-btn-secondary !py-1 !px-2.5 text-xs !text-red-600">Reject</button>
                    </div>
                  } @else { <span class="text-xs text-[#667085]">Reviewed</span> }
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `
})
export class AdminApplicationsComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly apps = signal<any[]>([]);
  readonly msg = signal('');
  ngOnInit(): void { this.load(); }
  load(): void { this.http.get<any[]>('/api/v1/admin/applications').subscribe((a) => this.apps.set(a)); }
  approve(id: string): void {
    this.http.post<any>(`/api/v1/admin/applications/${id}/approve`, { remarks: 'Verified and approved by Admin ERP.' })
      .subscribe((r) => { this.msg.set(`Approved! Station ${r.stationCode} & Device ${r.deviceCode} are now LIVE on the map.`); this.load(); });
  }
  reject(id: string): void {
    this.http.post(`/api/v1/admin/applications/${id}/reject`, { remarks: 'Additional verification documents required.' })
      .subscribe(() => { this.msg.set('Application rejected.'); this.load(); });
  }
}
