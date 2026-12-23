import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-admin-users',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="space-y-6">
      <h1 class="text-2xl font-bold text-[#102A43]">Users &amp; Charging Hosts</h1>
      <div class="qc-card overflow-x-auto">
        <table class="qc-table">
          <thead><tr><th>Name</th><th>Email</th><th>Roles</th><th>Status</th><th>Action</th></tr></thead>
          <tbody>
            @for (u of users(); track u.id) {
              <tr>
                <td class="font-semibold">{{ u.full_name }}</td>
                <td class="text-xs">{{ u.email }}</td>
                <td class="text-xs">{{ (u.roles || []).join(', ') }}</td>
                <td><span [class]="fmt.statusBadgeClass(u.status)">{{ u.status }}</span></td>
                <td>
                  <button type="button" (click)="toggle(u)" class="qc-btn-secondary !py-1 !px-2 text-xs">
                    {{ u.status === 'ACTIVE' ? 'Suspend' : 'Activate' }}
                  </button>
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `
})
export class AdminUsersComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly users = signal<any[]>([]);
  ngOnInit(): void { this.load(); }
  load(): void { this.http.get<any[]>('/api/v1/admin/users').subscribe((u) => this.users.set(u)); }
  toggle(u: any): void {
    const next = u.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE';
    this.http.post(`/api/v1/admin/users/${u.id}/status`, { status: next }).subscribe(() => this.load());
  }
}
