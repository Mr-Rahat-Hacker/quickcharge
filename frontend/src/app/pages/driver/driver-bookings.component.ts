import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterModule } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-driver-bookings',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <div class="space-y-6">
      <div class="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 class="text-2xl font-bold text-[#102A43]">My Bookings &amp; QR Check-In</h1>
          <p class="text-sm text-[#475467]">Tariffs are locked at booking confirmation time.</p>
        </div>
        <a routerLink="/find-charger" class="qc-btn-primary">+ New Booking</a>
      </div>

      @if (qrModal(); as b) {
        <div class="fixed inset-0 z-50 bg-black/50 flex items-center justify-center p-4">
          <div class="qc-card p-6 max-w-sm w-full text-center space-y-3">
            <h3 class="font-bold text-[#102A43]">{{ b.booking_reference }}</h3>
            <p class="text-xs text-[#475467]">{{ b.station_name }} · {{ b.port_label }}</p>
            @if (b.qrCodeImage) {
              <img [src]="b.qrCodeImage" alt="QR Code" class="mx-auto h-48 w-48 border rounded-lg p-2 bg-white" />
            }
            <div class="font-mono text-[11px] bg-[#F5F7F9] rounded p-2 break-all">{{ b.qr_code_token }}</div>
            <div class="flex gap-2">
              <button type="button" (click)="checkIn(b)" class="qc-btn-primary flex-1 !py-2 text-xs">Simulate QR Check-In</button>
              <button type="button" (click)="qrModal.set(null)" class="qc-btn-secondary !py-2 text-xs">Close</button>
            </div>
          </div>
        </div>
      }

      <div class="qc-card overflow-x-auto">
        <table class="qc-table">
          <thead>
            <tr><th>Ref</th><th>Station</th><th>Port</th><th>Start (IST)</th><th>Locked Tariff</th><th>Status</th><th>Actions</th></tr>
          </thead>
          <tbody>
            @for (b of bookings(); track b.id) {
              <tr>
                <td class="font-mono text-xs font-semibold">{{ b.booking_reference }}</td>
                <td><div class="font-medium">{{ b.station_name }}</div><div class="text-xs text-[#667085]">{{ b.station_area }}</div></td>
                <td class="text-xs">{{ b.port_label }}<br><span class="text-[#667085]">{{ b.connector_code }}</span></td>
                <td class="text-xs">{{ fmt.istDateTime(b.start_time) }}</td>
                <td class="text-xs font-semibold">{{ fmt.inr(b.agreed_tariff_paise_per_kwh) }}/kWh</td>
                <td><span [class]="fmt.statusBadgeClass(b.status)">{{ b.status }}</span></td>
                <td>
                  <div class="flex flex-wrap gap-1.5">
                    @if (b.status === 'CONFIRMED' || b.status === 'CHECKED_IN') {
                      <button type="button" (click)="openQr(b.id)" class="qc-btn-secondary !py-1 !px-2 text-xs">QR</button>
                      <button type="button" (click)="startCharging(b)" class="qc-btn-primary !py-1 !px-2 text-xs">Start Charge</button>
                      <button type="button" (click)="cancel(b.id)" class="text-xs font-semibold text-red-600 px-1.5">Cancel</button>
                    } @else if (b.session_id) {
                      <a [routerLink]="['/driver/charging', b.session_id]" class="text-xs font-semibold text-[#006B4F] hover:underline">Session &rarr;</a>
                    }
                  </div>
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `
})
export class DriverBookingsComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  readonly fmt = inject(FormatService);
  readonly bookings = signal<any[]>([]);
  readonly qrModal = signal<any>(null);

  ngOnInit(): void { this.load(); }

  load(): void {
    this.http.get<any[]>('/api/v1/bookings').subscribe((b) => this.bookings.set(b));
  }

  openQr(id: string): void {
    this.http.get<any>(`/api/v1/bookings/${id}`).subscribe((d) => this.qrModal.set(d));
  }

  checkIn(b: any): void {
    this.http.post(`/api/v1/bookings/${b.id}/check-in`, { qrCodeToken: b.qr_code_token }).subscribe(() => {
      this.qrModal.set(null);
      this.load();
    });
  }

  startCharging(b: any): void {
    this.http.post<any>('/api/v1/charging/start', {
      bookingId: b.id,
      stationId: b.station_id,
      portId: b.port_id
    }).subscribe((s) => this.router.navigate(['/driver/charging', s.id]));
  }

  cancel(id: string): void {
    this.http.post(`/api/v1/bookings/${id}/cancel`, { reason: 'Cancelled from dashboard' }).subscribe(() => this.load());
  }
}
