import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { AuthService } from '../../core/auth.service';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-field-portal',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  template: `
    <div class="min-h-screen bg-[#F5F7F9]">
      <header class="h-16 bg-[#102A43] text-white px-6 flex items-center justify-between">
        <div class="flex items-center gap-3">
          <img src="/assets/quickcharge-logo.svg" class="h-8 w-8" />
          <div>
            <div class="font-bold text-sm">QuickCharge Field Verification &amp; Technician Portal</div>
            <div class="text-[10px] text-[#B7E34B]">On-site GPS, Earthing, MCB &amp; Charger Verification</div>
          </div>
        </div>
        <button type="button" (click)="auth.logout()" class="rounded border border-slate-500 px-3 py-1.5 text-xs hover:bg-white/10">Logout</button>
      </header>

      <main class="qc-container py-8 space-y-6">
        <h1 class="text-2xl font-bold text-[#102A43]">Assigned Inspection Requests</h1>
        @if (msg()) { <div class="rounded-lg bg-[#E8F4F0] p-3 text-xs font-semibold text-[#006B4F]">{{ msg() }}</div> }

        <div class="grid gap-4 md:grid-cols-2">
          @for (vr of requests(); track vr.id) {
            <div class="qc-card p-5 space-y-3">
              <div class="flex items-start justify-between">
                <div>
                  <span class="font-mono text-xs font-semibold text-[#006B4F]">{{ vr.request_number }}</span>
                  <h3 class="font-bold text-[#102A43]">{{ vr.business_name || vr.applicant_name }}</h3>
                  <p class="text-xs text-[#475467]">{{ vr.applicant_name }} · {{ vr.mobile_number }}</p>
                </div>
                <span [class]="fmt.statusBadgeClass(vr.status)">{{ vr.status }}</span>
              </div>
              <div class="text-xs bg-[#F5F7F9] rounded-lg p-3 text-[#344054]">{{ vr.notes }}</div>
              @if (vr.status !== 'COMPLETED') {
                <button type="button" (click)="activeVr.set(vr)" class="qc-btn-primary w-full !py-2 text-xs">
                  Complete Inspection Checklist
                </button>
              }
            </div>
          }
        </div>

        @if (activeVr(); as vr) {
          <div class="fixed inset-0 z-50 bg-black/50 flex items-center justify-center p-4">
            <div class="qc-card p-6 max-w-lg w-full space-y-4">
              <h3 class="font-bold text-lg text-[#102A43]">Inspection: {{ vr.request_number }}</h3>
              <p class="text-xs text-[#667085]">Actual electrical commissioning remains subject to qualified licensed electrical inspector approval.</p>
              <div class="grid grid-cols-2 gap-3 text-xs">
                <div><label class="qc-label">Equipment Serial Verified</label><input class="qc-input" [(ngModel)]="form.equipmentSerialVerified" /></div>
                <div><label class="qc-label">MCB Rating Verified</label><input class="qc-input" [(ngModel)]="form.mcbRatingVerified" /></div>
              </div>
              <div class="grid grid-cols-2 gap-2 text-xs">
                <label class="flex items-center gap-2"><input type="checkbox" [(ngModel)]="form.gpsConfirmed" class="accent-[#006B4F]" /> GPS Coordinates Confirmed</label>
                <label class="flex items-center gap-2"><input type="checkbox" [(ngModel)]="form.parkingAccessible" class="accent-[#006B4F]" /> Parking Accessible</label>
                <label class="flex items-center gap-2"><input type="checkbox" [(ngModel)]="form.earthingChecked" class="accent-[#006B4F]" /> Proper Earthing Checked</label>
                <label class="flex items-center gap-2"><input type="checkbox" [(ngModel)]="form.electricalSafetyOk" class="accent-[#006B4F]" /> Electrical Safety OK</label>
              </div>
              <div>
                <label class="qc-label">Recommendation</label>
                <select class="qc-input" [(ngModel)]="form.recommendation">
                  <option value="APPROVE">APPROVE (Ready for Activation)</option>
                  <option value="INSTALLATION_REQUIRED">INSTALLATION_REQUIRED</option>
                  <option value="REINSPECTION_REQUIRED">REINSPECTION_REQUIRED</option>
                  <option value="REJECT">REJECT</option>
                </select>
              </div>
              <div><label class="qc-label">Technician Remarks</label><textarea class="qc-input" rows="2" [(ngModel)]="form.remarks"></textarea></div>
              <div class="flex gap-2">
                <button type="button" (click)="submitInspection(vr.id)" class="qc-btn-primary flex-1">Submit Report</button>
                <button type="button" (click)="activeVr.set(null)" class="qc-btn-secondary">Cancel</button>
              </div>
            </div>
          </div>
        }

        <div class="qc-card overflow-x-auto">
          <div class="p-4 border-b border-[#E4E7EC] font-bold text-sm text-[#102A43]">Generated Inspection Reports</div>
          <table class="qc-table">
            <thead><tr><th>Report #</th><th>Application</th><th>Inspector</th><th>Earthing</th><th>Recommendation</th></tr></thead>
            <tbody>
              @for (r of reports(); track r.id) {
                <tr>
                  <td class="font-mono text-xs font-semibold">{{ r.report_number }}</td>
                  <td class="text-xs">{{ r.business_name || r.applicant_name }}</td>
                  <td class="text-xs">{{ r.inspector_name }}</td>
                  <td><span [class]="r.earthing_checked ? 'qc-badge qc-badge-green' : 'qc-badge qc-badge-red'">{{ r.earthing_checked ? 'PASS' : 'FAIL' }}</span></td>
                  <td><span [class]="fmt.statusBadgeClass(r.recommendation)">{{ r.recommendation }}</span></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      </main>
    </div>
  `
})
export class FieldPortalComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly auth = inject(AuthService);
  readonly fmt = inject(FormatService);
  readonly requests = signal<any[]>([]);
  readonly reports = signal<any[]>([]);
  readonly activeVr = signal<any>(null);
  readonly msg = signal('');

  form: any = {
    latitude: 18.5904, longitude: 73.7997, gpsConfirmed: true, parkingAccessible: true,
    equipmentSerialVerified: 'SN-QC2026-VER', earthingChecked: true, mcbRatingVerified: '32A C-Curve MCB',
    electricalSafetyOk: true, recommendation: 'APPROVE', remarks: 'Site meets safety & accessibility checklist.'
  };

  ngOnInit(): void { this.load(); }
  load(): void {
    this.http.get<any[]>('/api/v1/field/inspections').subscribe((r) => this.requests.set(r));
    this.http.get<any[]>('/api/v1/field/reports').subscribe((rep) => this.reports.set(rep));
  }
  submitInspection(id: string): void {
    this.http.post<any>(`/api/v1/field/inspections/${id}/complete`, this.form).subscribe((res) => {
      this.msg.set(`Report ${res.reportNumber} generated! Application moved to ${res.nextApplicationStatus}.`);
      this.activeVr.set(null);
      this.load();
    });
  }
}
