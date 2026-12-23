import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-driver-notifications',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="space-y-6">
      <h1 class="text-2xl font-bold text-[#102A43]">Notifications</h1>
      <div class="space-y-3">
        @for (n of items(); track n.id) {
          <div class="qc-card p-4 flex items-start justify-between gap-4" [class.border-l-4]="!n.is_read" [class.border-l-[#006B4F]]="!n.is_read">
            <div>
              <div class="font-semibold text-sm text-[#102A43]">{{ n.title }}</div>
              <p class="text-xs text-[#475467] mt-1">{{ n.message }}</p>
              <p class="text-[11px] text-[#667085] mt-1">{{ fmt.istDateTime(n.created_at) }} · {{ n.type }}</p>
            </div>
            @if (!n.is_read) {
              <button type="button" (click)="markRead(n.id)" class="qc-btn-secondary !py-1 !px-2.5 text-xs shrink-0">Mark Read</button>
            }
          </div>
        } @empty {
          <div class="qc-card p-6 text-sm text-[#475467]">All caught up! No notifications yet.</div>
        }
      </div>
    </div>
  `
})
export class DriverNotificationsComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly items = signal<any[]>([]);
  ngOnInit(): void { this.load(); }
  load(): void { this.http.get<any[]>('/api/v1/notifications').subscribe((x) => this.items.set(x)); }
  markRead(id: string): void { this.http.post(`/api/v1/notifications/${id}/read`, {}).subscribe(() => this.load()); }
}
