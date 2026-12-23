import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { HeaderComponent } from '../../shared/header.component';
import { FooterComponent } from '../../shared/footer.component';
import { AuthService } from '../../core/auth.service';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-station-detail',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, HeaderComponent, FooterComponent],
  template: `
    <qc-header />

    <div class="qc-container py-8">
      @if (loading()) {
        <div class="py-20 text-center text-sm text-[#475467]">Loading station details...</div>
      } @else if (station(); as s) {
        <div class="mb-4 flex items-center justify-between flex-wrap gap-2 text-xs text-[#475467]">
          <div>
            <a routerLink="/find-charger" class="hover:text-[#006B4F] font-medium">&larr; Back to Map</a>
            <span class="mx-2">/</span>
            <span>{{ s.city }}</span>
            <span class="mx-2">/</span>
            <span class="text-[#102A43] font-semibold">{{ s.stationCode }}</span>
          </div>
          <div class="flex gap-2">
            <button type="button" (click)="toggleFav()" class="qc-btn-secondary !py-1.5 !px-3 text-xs">
              {{ s.isFavourite ? 'Saved' : 'Save Favourite' }}
            </button>
            <a [href]="'https://www.google.com/maps/dir/?api=1&destination=' + s.latitude + ',' + s.longitude"
               target="_blank" rel="noopener" class="qc-btn-secondary !py-1.5 !px-3 text-xs">
              Navigate
            </a>
          </div>
        </div>

        <div class="grid gap-8 lg:grid-cols-3">
          <!-- Main Info Column -->
          <div class="lg:col-span-2 space-y-6">
            <div class="grid gap-3 sm:grid-cols-3">
              <img [src]="s.primaryImageUrl || '/assets/images/smart-wallbox.jpg'" [alt]="s.name"
                   class="sm:col-span-2 h-72 w-full rounded-xl object-cover border border-[#E4E7EC]" />
              <img src="/assets/images/smart-wallbox.jpg" alt="Smart Charger Equipment"
                   class="h-72 w-full rounded-xl object-cover border border-[#E4E7EC] hidden sm:block" />
            </div>

            <div class="qc-card p-6">
              <div class="flex flex-wrap items-start justify-between gap-4">
                <div>
                  <div class="flex items-center gap-2 mb-1">
                    <span class="qc-badge qc-badge-green">Verified Host</span>
                    @if (s.hasSolar) { <span class="qc-badge qc-badge-blue">Solar Assisted</span> }
                    @if (s.isOpen24x7) { <span class="qc-badge qc-badge-grey">Open 24x7</span> }
                  </div>
                  <h1 class="text-2xl sm:text-3xl font-bold text-[#102A43]">{{ s.name }}</h1>
                  <p class="mt-1 text-sm text-[#475467]">{{ s.addressLine }}</p>
                </div>
                <div class="text-right">
                  <div class="text-2xl font-bold text-[#006B4F]">{{ fmt.inr(s.baseTariffPaisePerKwh) }}<span class="text-xs font-normal text-[#475467]">/kWh</span></div>
                  <div class="text-xs text-[#475467]">&#9733; {{ s.averageRating }} ({{ s.totalReviews }} reviews)</div>
                </div>
              </div>
              <p class="mt-4 text-sm text-[#344054] leading-relaxed">{{ s.description }}</p>

              <div class="mt-5 flex flex-wrap gap-2">
                @for (a of s.amenities; track a.amenity_code) {
                  <span class="rounded-lg border border-[#E4E7EC] bg-[#F5F7F9] px-3 py-1 text-xs font-medium text-[#344054]">{{ a.label }}</span>
                }
              </div>
            </div>

            <!-- Ports & Equipment -->
            <div class="qc-card p-6">
              <h2 class="text-lg font-bold text-[#102A43] mb-4">Charging Ports &amp; Equipment</h2>
              <div class="space-y-3">
                @for (p of s.ports; track p.id) {
                  <div (click)="selectedPortId = p.id"
                       [class.border-[#006B4F]]="selectedPortId === p.id"
                       [class.bg-[#E8F4F0]/40]="selectedPortId === p.id"
                       class="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-[#E4E7EC] p-4 cursor-pointer transition">
                    <div>
                      <div class="flex items-center gap-2">
                        <span class="font-semibold text-sm text-[#102A43]">{{ p.port_label }}</span>
                        <span [class]="fmt.statusBadgeClass(p.status)">{{ p.status }}</span>
                        <span class="qc-badge qc-badge-grey">{{ p.current_type }}</span>
                      </div>
                      <p class="text-xs text-[#475467] mt-1">
                        {{ p.connector_name }} · {{ fmt.kw(p.max_power_w) }} · {{ p.manufacturer }} {{ p.model }}
                      </p>
                      <p class="text-[11px] text-[#667085] mt-0.5">
                        Device: {{ p.device_code }} ({{ p.online_status }}) · Protocol: {{ p.protocol }}
                      </p>
                    </div>
                    <div class="text-right">
                      <div class="font-bold text-[#102A43]">{{ fmt.inr(p.tariff_paise_per_kwh) }}/kWh</div>
                      <div class="text-[11px] text-[#006B4F] font-medium">{{ selectedPortId === p.id ? 'Selected' : 'Select port' }}</div>
                    </div>
                  </div>
                }
              </div>
            </div>

            <!-- Interactive Charging Cost Estimator -->
            <div class="qc-card p-6">
              <div class="flex items-center justify-between mb-4">
                <h2 class="text-lg font-bold text-[#102A43]">Charging Cost Estimator</h2>
                <span class="text-[11px] font-medium text-[#475467]">Estimate only — actual bill uses meter</span>
              </div>
              <div class="grid gap-4 sm:grid-cols-3">
                <div>
                  <label class="qc-label">Battery Capacity (kWh)</label>
                  <input type="number" class="qc-input" [(ngModel)]="estBatteryKwh" min="1" max="120" />
                </div>
                <div>
                  <label class="qc-label">Current Battery %</label>
                  <input type="number" class="qc-input" [(ngModel)]="estCurrentPct" min="0" max="95" />
                </div>
                <div>
                  <label class="qc-label">Target Battery %</label>
                  <input type="number" class="qc-input" [(ngModel)]="estTargetPct" min="5" max="100" />
                </div>
              </div>
              <button type="button" (click)="calculateEstimate()" class="qc-btn-secondary mt-4 !py-2 text-xs">
                Calculate Estimate
              </button>
              @if (estimate(); as e) {
                <div class="mt-4 grid gap-3 sm:grid-cols-3 rounded-lg bg-[#F5F7F9] border border-[#E4E7EC] p-4 text-sm">
                  <div><div class="text-xs text-[#475467]">Est. Energy</div><div class="font-bold text-[#102A43]">{{ e.estimatedEnergyKwh }} kWh</div></div>
                  <div><div class="text-xs text-[#475467]">Est. Duration</div><div class="font-bold text-[#102A43]">~{{ e.estimatedDurationMinutes }} mins</div></div>
                  <div><div class="text-xs text-[#475467]">Est. Total Cost</div><div class="font-bold text-[#006B4F]">{{ fmt.inr(e.estimatedTotalPaise) }}</div></div>
                </div>
              }
            </div>

            <!-- Reviews -->
            <div class="qc-card p-6">
              <h2 class="text-lg font-bold text-[#102A43] mb-4">Verified Driver Reviews</h2>
              @if (reviews().length === 0) {
                <p class="text-sm text-[#475467]">No reviews yet for this charging station.</p>
              } @else {
                <div class="space-y-4">
                  @for (r of reviews(); track r.id) {
                    <div class="border-b border-[#F2F4F7] pb-4 last:border-0 last:pb-0">
                      <div class="flex items-center justify-between text-sm">
                        <span class="font-semibold text-[#102A43]">{{ r.author_name }}</span>
                        <span class="text-xs font-semibold text-[#006B4F]">&#9733; {{ r.rating }}/5</span>
                      </div>
                      @if (r.title) { <div class="text-sm font-medium text-[#182230] mt-1">{{ r.title }}</div> }
                      <p class="text-xs text-[#475467] mt-1">{{ r.comment }}</p>
                    </div>
                  }
                </div>
              }
            </div>
          </div>

          <!-- Booking Sidebar -->
          <div class="space-y-6">
            <div class="qc-card p-6 sticky top-20">
              <h2 class="text-lg font-bold text-[#102A43] mb-1">Reserve Charging Slot</h2>
              <p class="text-xs text-[#475467] mb-5">Tariff &amp; fees are locked at confirmation. Protected by PostgreSQL overlap constraints.</p>

              @if (bookingError()) {
                <div class="mb-4 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-700">{{ bookingError() }}</div>
              }
              @if (bookingSuccess(); as bk) {
                <div class="mb-4 rounded-lg border border-green-200 bg-green-50 p-4 text-xs text-[#006B4F] space-y-2">
                  <div class="font-bold">Booking Confirmed: {{ bk.booking_reference }}</div>
                  @if (bk.qrCodeImage) {
                    <img [src]="bk.qrCodeImage" alt="Booking QR Code" class="mx-auto h-36 w-36 rounded border bg-white p-1" />
                  }
                  <a routerLink="/driver/bookings" class="qc-btn-primary w-full !py-2 text-xs">Go to My Bookings</a>
                </div>
              }

              <div class="space-y-3">
                @if (vehicles().length > 0) {
                  <div>
                    <label class="qc-label">Your EV (Compatibility Check)</label>
                    <select class="qc-input" [(ngModel)]="selectedVehicleId">
                      <option value="">Skip compatibility check</option>
                      @for (v of vehicles(); track v.id) {
                        <option [value]="v.id">{{ v.manufacturer_name }} {{ v.model_name }} ({{ v.registration_number }})</option>
                      }
                    </select>
                  </div>
                }
                <div>
                  <label class="qc-label">Start Date &amp; Time</label>
                  <input type="datetime-local" class="qc-input" [(ngModel)]="slotStart" />
                </div>
                <div>
                  <label class="qc-label">Duration (Minutes)</label>
                  <select class="qc-input" [(ngModel)]="slotDurationMins">
                    <option [ngValue]="30">30 minutes</option>
                    <option [ngValue]="60">60 minutes</option>
                    <option [ngValue]="90">90 minutes</option>
                    <option [ngValue]="120">2 hours</option>
                  </select>
                </div>

                <div class="rounded-lg bg-[#F5F7F9] border border-[#E4E7EC] p-3 text-xs space-y-1">
                  <div class="flex justify-between"><span>Base Tariff</span><span class="font-semibold">{{ fmt.inr(s.baseTariffPaisePerKwh) }}/kWh</span></div>
                  <div class="flex justify-between"><span>Parking Fee</span><span>{{ fmt.inr(s.parkingFeePaise) }}</span></div>
                  <div class="flex justify-between"><span>Service Fee</span><span>{{ fmt.inr(s.serviceFeePaise) }}</span></div>
                </div>

                @if (auth.isAuthenticated()) {
                  <button type="button" (click)="bookNow()" [disabled]="bookingBusy()" class="qc-btn-primary w-full !py-3">
                    {{ bookingBusy() ? 'Confirming Slot...' : 'Book Now & Lock Tariff' }}
                  </button>
                } @else {
                  <a routerLink="/login" class="qc-btn-primary w-full !py-3">Login to Reserve Slot</a>
                }
              </div>

              <div class="mt-5 border-t border-[#E4E7EC] pt-4 text-xs text-[#475467]">
                <div class="font-semibold text-[#102A43] mb-1">Host: {{ s.host?.businessName || s.host?.name }}</div>
                <div>{{ s.host?.totalSessionsHosted }} sessions hosted · &#9733; {{ s.host?.rating }}</div>
                <p class="mt-2 text-[11px]">{{ s.cancellationPolicy }}</p>
              </div>
            </div>
          </div>
        </div>
      }
    </div>

    <qc-footer />
  `
})
export class StationDetailComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  readonly auth = inject(AuthService);
  readonly fmt = inject(FormatService);

  readonly loading = signal(true);
  readonly station = signal<any>(null);
  readonly reviews = signal<any[]>([]);
  readonly vehicles = signal<any[]>([]);
  readonly estimate = signal<any>(null);
  readonly bookingBusy = signal(false);
  readonly bookingError = signal('');
  readonly bookingSuccess = signal<any>(null);

  selectedPortId = '';
  selectedVehicleId = '';
  slotStart = new Date(Date.now() + 3600_000).toISOString().slice(0, 16);
  slotDurationMins = 60;

  estBatteryKwh = 40.5;
  estCurrentPct = 20;
  estTargetPct = 80;

  private stationId = '';

  ngOnInit(): void {
    this.stationId = this.route.snapshot.paramMap.get('id') || '';
    this.http.get<any>(`/api/v1/stations/${this.stationId}`).subscribe({
      next: (s) => {
        this.station.set(s);
        if (s.ports?.length) {
          const free = s.ports.find((p: any) => p.status === 'AVAILABLE') || s.ports[0];
          this.selectedPortId = free.id;
        }
        this.loading.set(false);
      },
      error: () => this.loading.set(false)
    });
    this.http.get<any[]>(`/api/v1/stations/${this.stationId}/reviews`).subscribe({
      next: (r) => this.reviews.set(r),
      error: () => {}
    });
    if (this.auth.isAuthenticated()) {
      this.http.get<any[]>('/api/v1/vehicles').subscribe({
        next: (v) => {
          this.vehicles.set(v);
          const def = v.find((x) => x.is_default) || v[0];
          if (def) this.selectedVehicleId = def.id;
        },
        error: () => {}
      });
    }
  }

  calculateEstimate(): void {
    const s = this.station();
    const port = s?.ports?.find((p: any) => p.id === this.selectedPortId);
    this.http.post(`/api/v1/stations/${this.stationId}/estimate`, {
      batteryCapacityWh: Math.round(this.estBatteryKwh * 1000),
      currentPercent: this.estCurrentPct,
      targetPercent: this.estTargetPct,
      portPowerW: port?.max_power_w || 7400
    }).subscribe({
      next: (res) => this.estimate.set(res)
    });
  }

  toggleFav(): void {
    if (!this.auth.isAuthenticated()) {
      this.router.navigate(['/login']);
      return;
    }
    this.http.post<any>(`/api/v1/stations/${this.stationId}/favourite`, {}).subscribe({
      next: (res) => this.station.update((s) => ({ ...s, isFavourite: res.isFavourite }))
    });
  }

  bookNow(): void {
    if (!this.selectedPortId) {
      this.bookingError.set('Please select a charging port.');
      return;
    }
    this.bookingBusy.set(true);
    this.bookingError.set('');
    const start = new Date(this.slotStart);
    const end = new Date(start.getTime() + this.slotDurationMins * 60_000);
    this.http.post<any>('/api/v1/bookings', {
      stationId: this.stationId,
      portId: this.selectedPortId,
      vehicleId: this.selectedVehicleId || null,
      startTime: start.toISOString(),
      endTime: end.toISOString()
    }, {
      headers: { 'Idempotency-Key': `bk-${this.stationId}-${start.getTime()}` }
    }).subscribe({
      next: (res) => {
        this.bookingSuccess.set(res);
        this.bookingBusy.set(false);
      },
      error: (err) => {
        this.bookingError.set(err?.error?.message || 'Unable to confirm booking. Please try another slot or vehicle.');
        this.bookingBusy.set(false);
      }
    });
  }
}
