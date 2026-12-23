import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-driver-support',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="space-y-6">
      <div class="flex items-center justify-between">
        <h1 class="text-2xl font-bold text-[#102A43]">Support Tickets</h1>
        <button type="button" (click)="showNew.set(!showNew())" class="qc-btn-primary">+ New Ticket</button>
      </div>
      @if (showNew()) {
        <form (ngSubmit)="submit()" class="qc-card p-5 space-y-3">
          <div class="grid sm:grid-cols-2 gap-3">
            <div>
              <label class="qc-label">Category</label>
              <select class="qc-input" name="cat" [(ngModel)]="category">
                <option value="CHARGING">Charging Issue</option>
                <option value="BILLING">Billing &amp; Invoice</option>
                <option value="BOOKING">Booking</option>
                <option value="APP">App / Offline Sync</option>
              </select>
            </div>
            <div><label class="qc-label">Subject</label><input class="qc-input" name="subj" [(ngModel)]="subject" required /></div>
          </div>
          <div><label class="qc-label">Description</label><textarea class="qc-input" rows="3" name="desc" [(ngModel)]="description" required></textarea></div>
          <button type="submit" class="qc-btn-primary">Submit Ticket</button>
        </form>
      }
      <div class="qc-card overflow-x-auto">
        <table class="qc-table">
          <thead><tr><th>Ticket #</th><th>Category</th><th>Subject</th><th>Priority</th><th>Status</th></tr></thead>
          <tbody>
            @for (t of tickets(); track t.id) {
              <tr>
                <td class="font-mono text-xs font-semibold">{{ t.ticket_number }}</td>
                <td class="text-xs">{{ t.category }}</td>
                <td class="font-medium">{{ t.subject }}</td>
                <td><span class="qc-badge qc-badge-grey">{{ t.priority }}</span></td>
                <td><span [class]="fmt.statusBadgeClass(t.status)">{{ t.status }}</span></td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `
})
export class DriverSupportComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly tickets = signal<any[]>([]);
  readonly showNew = signal(false);
  category = 'CHARGING';
  subject = '';
  description = '';
  ngOnInit(): void { this.load(); }
  load(): void { this.http.get<any[]>('/api/v1/support/tickets').subscribe((t) => this.tickets.set(t)); }
  submit(): void {
    this.http.post('/api/v1/support/tickets', { category: this.category, subject: this.subject, description: this.description })
      .subscribe(() => { this.showNew.set(false); this.subject = ''; this.description = ''; this.load(); });
  }
}
