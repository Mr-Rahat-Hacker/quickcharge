import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { AuthService } from '../../core/auth.service';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-driver-profile',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="space-y-6 max-w-3xl">
      <h1 class="text-2xl font-bold text-[#102A43]">Account Profile &amp; Security</h1>
      <div class="qc-card p-6 space-y-4">
        <div class="grid sm:grid-cols-2 gap-4">
          <div><label class="qc-label">Full Name</label><input class="qc-input" [(ngModel)]="fullName" /></div>
          <div><label class="qc-label">Mobile Number</label><input class="qc-input" [(ngModel)]="mobileNumber" /></div>
        </div>
        <div class="flex flex-wrap gap-2 text-xs">
          @for (r of auth.user()?.roles || []; track r) {
            <span class="qc-badge qc-badge-green">{{ r }}</span>
          }
        </div>
        <button type="button" (click)="save()" class="qc-btn-primary">Save Profile</button>
        @if (saved()) { <span class="ml-3 text-xs font-semibold text-[#006B4F]">Saved!</span> }
      </div>

      <div class="qc-card p-6">
        <h2 class="font-bold text-[#102A43] mb-3">Recent Login Audit History</h2>
        <div class="overflow-x-auto">
          <table class="qc-table">
            <thead><tr><th>Time (IST)</th><th>Status</th><th>IP Address</th></tr></thead>
            <tbody>
              @for (h of history(); track h.id) {
                <tr>
                  <td class="text-xs">{{ fmt.istDateTime(h.created_at) }}</td>
                  <td><span [class]="h.success ? 'qc-badge qc-badge-green' : 'qc-badge qc-badge-red'">{{ h.success ? 'SUCCESS' : h.failure_reason }}</span></td>
                  <td class="font-mono text-xs">{{ h.ip_address || 'local' }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      </div>
    </div>
  `
})
export class DriverProfileComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly auth = inject(AuthService);
  readonly fmt = inject(FormatService);
  fullName = '';
  mobileNumber = '';
  readonly saved = signal(false);
  readonly history = signal<any[]>([]);

  ngOnInit(): void {
    this.fullName = this.auth.user()?.fullName || '';
    this.mobileNumber = this.auth.user()?.mobileNumber || '';
    this.http.get<any[]>('/api/v1/auth/login-history').subscribe((h) => this.history.set(h));
  }

  save(): void {
    this.http.put('/api/v1/auth/me', { fullName: this.fullName, mobileNumber: this.mobileNumber }).subscribe(() => {
      this.saved.set(true);
      this.auth.refreshMe().subscribe();
      setTimeout(() => this.saved.set(false), 3000);
    });
  }
}
