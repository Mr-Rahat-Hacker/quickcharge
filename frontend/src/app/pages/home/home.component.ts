import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterModule } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { HeaderComponent } from '../../shared/header.component';
import { FooterComponent } from '../../shared/footer.component';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-home',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, HeaderComponent, FooterComponent],
  template: `
    <qc-header />

    <!-- Hero Section -->
    <section class="relative overflow-hidden bg-[#102A43] text-white">
      <div class="absolute inset-0">
        <img src="/assets/images/hero-pune-ev.jpg" alt="EV charging outside a Pune home" class="h-full w-full object-cover object-center opacity-35" />
        <div class="absolute inset-0 bg-gradient-to-r from-[#102A43]/95 via-[#102A43]/80 to-[#102A43]/40"></div>
      </div>

      <div class="qc-container relative py-16 lg:py-24">
        <div class="max-w-2xl">
          <div class="mb-4 inline-flex items-center gap-2 rounded-full border border-[#B7E34B]/40 bg-[#006B4F]/40 px-3.5 py-1 text-xs font-semibold text-[#B7E34B]">
            Now Launching Across Pune, PCMC, Highways &amp; Rural Maharashtra
          </div>
          <h1 class="text-4xl sm:text-5xl lg:text-6xl font-extrabold tracking-tight leading-[1.08]">
            Charge Anywhere.<br>Earn Everywhere.
          </h1>
          <p class="mt-5 text-base sm:text-lg text-slate-200 leading-relaxed max-w-xl">
            Discover verified EV charging points near you or transform your available parking space and electricity connection into a reliable earning opportunity.
          </p>

          <div class="mt-7 flex flex-wrap gap-3">
            <a routerLink="/find-charger" class="qc-btn-primary !bg-[#B7E34B] !text-[#102A43] hover:!bg-[#a6d23b] !px-6 !py-3">
              Find a Charger
            </a>
            <a routerLink="/become-a-host" class="qc-btn-secondary !border-white/30 !bg-white/10 !text-white hover:!bg-white/20 !px-6 !py-3">
              Become a Charging Host
            </a>
          </div>
        </div>

        <!-- Functional Search Widget -->
        <form (ngSubmit)="search()" class="mt-10 rounded-xl border border-white/15 bg-white p-4 sm:p-5 text-[#182230] shadow-xl">
          <div class="grid gap-3 md:grid-cols-2 lg:grid-cols-6 items-end">
            <div class="lg:col-span-2">
              <label class="qc-label">Location</label>
              <div class="flex gap-1.5">
                <input class="qc-input" name="location" [(ngModel)]="searchQuery" placeholder="Hinjawadi, Baner, Lonavala..." />
                <button type="button" (click)="useCurrentLocation()" title="Use current GPS location" class="qc-btn-secondary !px-3 shrink-0">
                  <svg class="h-4 w-4 text-[#006B4F]" fill="none" stroke="currentColor" stroke-width="2" viewBox="0 0 24 24">
                    <path stroke-linecap="round" stroke-linejoin="round" d="M12 8a4 4 0 100 8 4 4 0 000-8zm0-6v2m0 16v2M2 12h2m16 0h2"/>
                  </svg>
                </button>
              </div>
            </div>
            <div>
              <label class="qc-label">Vehicle Category</label>
              <select class="qc-input" name="category" [(ngModel)]="vehicleCategory">
                <option value="">All EVs</option>
                <option value="CAR">Electric Car</option>
                <option value="TWO_WHEELER">2-Wheeler Scooter</option>
                <option value="THREE_WHEELER">3-Wheeler Auto</option>
                <option value="COMMERCIAL">Commercial EV</option>
              </select>
            </div>
            <div>
              <label class="qc-label">Connector Type</label>
              <select class="qc-input" name="connector" [(ngModel)]="connectorCode">
                <option value="">Any Connector</option>
                <option value="TYPE_2_AC">Type 2 AC</option>
                <option value="CCS2_DC">CCS2 DC Fast</option>
                <option value="BHARAT_AC001">Bharat AC-001</option>
                <option value="ATHER_LECCS">LECCS (2W)</option>
              </select>
            </div>
            <div>
              <label class="qc-label">Preferred Date</label>
              <input type="date" class="qc-input" name="date" [(ngModel)]="preferredDate" />
            </div>
            <div>
              <button type="submit" class="qc-btn-primary w-full !py-2.5">Search Chargers</button>
            </div>
          </div>
        </form>

        <!-- Live DB-Backed Network Metrics -->
        @if (summary()) {
          <div class="mt-8 grid grid-cols-2 md:grid-cols-4 gap-4 border-t border-white/15 pt-6">
            <div>
              <div class="text-2xl font-bold text-[#B7E34B]">{{ summary().active_stations }}</div>
              <div class="text-xs text-slate-300">Active Verified Stations</div>
            </div>
            <div>
              <div class="text-2xl font-bold text-white">{{ summary().available_ports }} / {{ summary().total_ports }}</div>
              <div class="text-xs text-slate-300">Charging Ports Available Now</div>
            </div>
            <div>
              <div class="text-2xl font-bold text-white">{{ summary().highway_stations + summary().rural_stations }}</div>
              <div class="text-xs text-slate-300">Highway &amp; Rural Points</div>
            </div>
            <div>
              <div class="text-2xl font-bold text-[#B7E34B]">{{ fmt.kwh(summary().total_energy_wh) }}</div>
              <div class="text-xs text-slate-300">Clean Energy Delivered</div>
            </div>
          </div>
        }
      </div>
    </section>

    <!-- Nearby Charging Locations -->
    <section class="py-16 bg-white">
      <div class="qc-container">
        <div class="flex flex-col sm:flex-row sm:items-end justify-between gap-4 mb-8">
          <div>
            <p class="text-xs font-semibold uppercase tracking-wider text-[#006B4F]">Live Network · Pune &amp; Beyond</p>
            <h2 class="mt-1 text-2xl sm:text-3xl font-bold text-[#102A43]">Nearby Charging Locations</h2>
          </div>
          <a routerLink="/find-charger" class="text-sm font-semibold text-[#006B4F] hover:underline">Explore full interactive map &rarr;</a>
        </div>

        <div class="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
          @for (s of nearbyStations(); track s.id) {
            <a [routerLink]="['/stations', s.id]" class="qc-card overflow-hidden hover:border-[#006B4F]/50 transition group">
              <div class="relative h-44 bg-[#F5F7F9] overflow-hidden">
                <img [src]="s.primaryImageUrl || '/assets/images/smart-wallbox.jpg'" [alt]="s.name" class="h-full w-full object-cover group-hover:scale-105 transition duration-300" />
                <span [class]="fmt.statusBadgeClass(s.markerStatus)" class="absolute top-3 left-3 shadow-sm">
                  {{ s.markerStatus }}
                </span>
                @if (s.hasSolar) {
                  <span class="absolute top-3 right-3 rounded-full bg-[#102A43]/85 px-2.5 py-0.5 text-[11px] font-semibold text-[#B7E34B]">Solar</span>
                }
              </div>
              <div class="p-4">
                <div class="flex items-start justify-between gap-2">
                  <h3 class="font-semibold text-[#102A43] line-clamp-1">{{ s.name }}</h3>
                  <span class="shrink-0 text-xs font-semibold text-[#006B4F]">&#9733; {{ s.averageRating }}</span>
                </div>
                <p class="mt-1 text-xs text-[#475467]">{{ s.area }}, {{ s.city }} · {{ s.distanceKm }} km away</p>
                <div class="mt-4 flex items-center justify-between border-t border-[#F2F4F7] pt-3">
                  <div>
                    <span class="text-base font-bold text-[#102A43]">{{ fmt.inr(s.baseTariffPaisePerKwh) }}</span>
                    <span class="text-xs text-[#475467]">/kWh</span>
                  </div>
                  <div class="text-xs font-medium text-[#344054]">
                    {{ s.availablePorts }}/{{ s.totalPorts }} ports · up to {{ fmt.kw(s.maxPowerW) }}
                  </div>
                </div>
              </div>
            </a>
          }
        </div>
      </div>
    </section>

    <!-- How QuickCharge Works -->
    <section class="py-16 bg-[#F5F7F9] border-y border-[#E4E7EC]">
      <div class="qc-container">
        <div class="text-center max-w-2xl mx-auto mb-12">
          <p class="text-xs font-semibold uppercase tracking-wider text-[#006B4F]">Simple &amp; Transparent</p>
          <h2 class="mt-1 text-2xl sm:text-3xl font-bold text-[#102A43]">How QuickCharge Works</h2>
        </div>
        <div class="grid gap-6 md:grid-cols-4">
          @for (step of steps; track step.num) {
            <div class="qc-card p-6">
              <div class="mb-4 inline-flex h-10 w-10 items-center justify-center rounded-lg bg-[#006B4F] text-sm font-bold text-[#B7E34B]">
                {{ step.num }}
              </div>
              <h3 class="font-semibold text-[#102A43] mb-2">{{ step.title }}</h3>
              <p class="text-sm text-[#475467] leading-relaxed">{{ step.desc }}</p>
            </div>
          }
        </div>
      </div>
    </section>

    <!-- Urban, Highway & Rural Scenarios -->
    <section class="py-16 bg-white">
      <div class="qc-container">
        <div class="max-w-2xl mb-10">
          <p class="text-xs font-semibold uppercase tracking-wider text-[#006B4F]">Built for Real India</p>
          <h2 class="mt-1 text-2xl sm:text-3xl font-bold text-[#102A43]">Highway, Urban &amp; Rural Charging</h2>
        </div>
        <div class="grid gap-6 lg:grid-cols-3">
          <div class="qc-card overflow-hidden">
            <img src="/assets/images/highway-dhaba.jpg" alt="Highway Dhaba EV Station" class="h-48 w-full object-cover" />
            <div class="p-5">
              <h3 class="font-bold text-[#102A43]">Highway Dhabas &amp; Restaurants</h3>
              <p class="mt-2 text-sm text-[#475467]">Fast DC &amp; AC charging along Pune–Mumbai and Pune–Nashik corridors while drivers dine and rest.</p>
            </div>
          </div>
          <div class="qc-card overflow-hidden">
            <img src="/assets/images/rural-kirana.jpg" alt="Rural Kirana Store EV Charging" class="h-48 w-full object-cover" />
            <div class="p-5">
              <h3 class="font-bold text-[#102A43]">Rural Kirana &amp; Tea Stalls</h3>
              <p class="mt-2 text-sm text-[#475467]">Offline-resilient 2W/3W smart charging enabling village entrepreneurs across Pune district to earn daily.</p>
            </div>
          </div>
          <div class="qc-card overflow-hidden">
            <img src="/assets/images/urban-society.jpg" alt="Residential Society Charging" class="h-48 w-full object-cover" />
            <div class="p-5">
              <h3 class="font-bold text-[#102A43]">Homes, Societies &amp; Offices</h3>
              <p class="mt-2 text-sm text-[#475467]">Verified private driveways, apartment societies, and IT park hubs with automated meter-based billing.</p>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- Host Earnings Calculator -->
    <section class="py-16 bg-[#F5F7F9] border-y border-[#E4E7EC]">
      <div class="qc-container">
        <div class="grid gap-10 lg:grid-cols-2 items-center">
          <div>
            <p class="text-xs font-semibold uppercase tracking-wider text-[#006B4F]">Host Economics</p>
            <h2 class="mt-1 text-2xl sm:text-3xl font-bold text-[#102A43]">Estimate Your Monthly Host Earnings</h2>
            <p class="mt-3 text-sm text-[#475467] leading-relaxed">
              Turn idle parking space and approved electrical capacity into recurring income. Every session uses verified meter readings, transparent 10% default platform commission, and scheduled bank/UPI settlements.
            </p>
            <img src="/assets/images/smart-wallbox.jpg" alt="QuickCharge Smart Wallbox" class="mt-6 h-56 w-full rounded-xl object-cover border border-[#E4E7EC]" />
          </div>

          <div class="qc-card p-6 sm:p-8">
            <div class="space-y-5">
              <div>
                <div class="flex justify-between text-sm font-medium mb-1">
                  <label>Charging Sessions per Day</label>
                  <span class="font-bold text-[#006B4F]">{{ calcSessions }} sessions</span>
                </div>
                <input type="range" min="1" max="20" [(ngModel)]="calcSessions" class="w-full accent-[#006B4F]" />
              </div>
              <div>
                <div class="flex justify-between text-sm font-medium mb-1">
                  <label>Avg Energy per Session</label>
                  <span class="font-bold text-[#006B4F]">{{ calcKwh }} kWh</span>
                </div>
                <input type="range" min="3" max="40" [(ngModel)]="calcKwh" class="w-full accent-[#006B4F]" />
              </div>
              <div>
                <div class="flex justify-between text-sm font-medium mb-1">
                  <label>Tariff per kWh</label>
                  <span class="font-bold text-[#006B4F]">&#8377;{{ calcTariff }}/kWh</span>
                </div>
                <input type="range" min="10" max="25" [(ngModel)]="calcTariff" class="w-full accent-[#006B4F]" />
              </div>

              <div class="rounded-lg bg-[#102A43] p-5 text-white">
                <div class="flex justify-between text-xs text-slate-300">
                  <span>Monthly Gross Billing</span>
                  <span>&#8377;{{ monthlyGross.toLocaleString('en-IN') }}</span>
                </div>
                <div class="mt-1 flex justify-between text-xs text-slate-300">
                  <span>Platform Commission (10%)</span>
                  <span>- &#8377;{{ monthlyComm.toLocaleString('en-IN') }}</span>
                </div>
                <div class="mt-3 flex items-baseline justify-between border-t border-slate-700 pt-3">
                  <span class="text-sm font-semibold">Est. Host Net Payout</span>
                  <span class="text-2xl font-bold text-[#B7E34B]">&#8377;{{ monthlyNet.toLocaleString('en-IN') }}</span>
                </div>
                <p class="mt-2 text-[11px] text-slate-400">*Estimate only before electricity supply costs. Actual payouts follow measured kWh consumption.</p>
              </div>
              <a routerLink="/host/onboarding" class="qc-btn-primary w-full">Start Host Registration</a>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- Trust, Safety & FAQ Preview -->
    <section class="py-16 bg-white">
      <div class="qc-container">
        <div class="grid gap-10 lg:grid-cols-2">
          <div>
            <p class="text-xs font-semibold uppercase tracking-wider text-[#006B4F]">Safety &amp; Verification</p>
            <h2 class="mt-1 text-2xl font-bold text-[#102A43]">Every Station Passes Multi-Stage Checks</h2>
            <ul class="mt-6 space-y-4 text-sm text-[#344054]">
              <li class="flex gap-3"><span class="qc-badge qc-badge-green shrink-0">01</span> Document review for ownership, identity &amp; MSEDCL electricity bill.</li>
              <li class="flex gap-3"><span class="qc-badge qc-badge-green shrink-0">02</span> On-site field verifier inspection for GPS, parking access, earthing &amp; MCB safety.</li>
              <li class="flex gap-3"><span class="qc-badge qc-badge-green shrink-0">03</span> Privacy protection: residential host door addresses stay masked until booking confirmation.</li>
              <li class="flex gap-3"><span class="qc-badge qc-badge-green shrink-0">04</span> Append-only audit logs and meter sequence checks for anomaly review.</li>
            </ul>
          </div>
          <div>
            <p class="text-xs font-semibold uppercase tracking-wider text-[#006B4F]">FAQ</p>
            <h2 class="mt-1 text-2xl font-bold text-[#102A43]">Common Questions</h2>
            <div class="mt-6 space-y-3">
              @for (f of faqs; track f.q) {
                <details class="qc-card p-4 group">
                  <summary class="cursor-pointer font-semibold text-sm text-[#102A43]">{{ f.q }}</summary>
                  <p class="mt-2 text-sm text-[#475467]">{{ f.a }}</p>
                </details>
              }
            </div>
          </div>
        </div>
      </div>
    </section>

    <qc-footer />
  `
})
export class HomeComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  readonly fmt = inject(FormatService);

  searchQuery = '';
  vehicleCategory = '';
  connectorCode = '';
  preferredDate = new Date().toISOString().slice(0, 10);

  calcSessions = 5;
  calcKwh = 12;
  calcTariff = 15;

  readonly summary = signal<any>(null);
  readonly nearbyStations = signal<any[]>([]);

  readonly steps = [
    { num: '01', title: 'Search & Verify', desc: 'Filter chargers by connector compatibility, power rating, solar availability, and highway corridor.' },
    { num: '02', title: 'Reserve Slot', desc: 'Book an overlap-protected time slot with your tariff and fees locked at booking time.' },
    { num: '03', title: 'QR Check-In & Charge', desc: 'Check in via QR code and monitor real-time power, voltage, and meter readings over WebSocket.' },
    { num: '04', title: 'Meter-Based Payment', desc: 'Pay only for measured kWh delivered with instant downloadable PDF invoice & transparent host split.' }
  ];

  readonly faqs = [
    { q: 'Can an existing EV driver become a charging host?', a: 'Yes. Use the same account to submit the 9-step Host Onboarding Wizard and manage both driving and hosting seamlessly.' },
    { q: 'What happens if internet drops in a rural area during charging?', a: 'QuickCharge buffers meter events locally on the virtual charger and reconciles them in sequence once connectivity returns.' },
    { q: 'Are residential host addresses publicly visible?', a: 'No. Private residential stations display only an approximate area pin until a driver confirms a booking.' },
    { q: 'Are payments real in this development build?', a: 'No. Local development uses a safe Mock Payment Gateway and simulated IoT telemetry for verification.' }
  ];

  get monthlyGross(): number { return this.calcSessions * this.calcKwh * this.calcTariff * 30; }
  get monthlyComm(): number { return Math.round(this.monthlyGross * 0.10); }
  get monthlyNet(): number { return this.monthlyGross - this.monthlyComm; }

  ngOnInit(): void {
    this.http.get('/api/v1/public/network-summary').subscribe({
      next: (res) => this.summary.set(res),
      error: () => {}
    });
    this.http.get<any>('/api/v1/stations/nearby?lat=18.5904&lng=73.7997&radiusKm=45&size=6').subscribe({
      next: (res) => this.nearbyStations.set(res.items || []),
      error: () => {}
    });
  }

  useCurrentLocation(): void {
    if (navigator.geolocation) {
      navigator.geolocation.getCurrentPosition(
        (pos) => {
          this.router.navigate(['/find-charger'], {
            queryParams: { lat: pos.coords.latitude.toFixed(4), lng: pos.coords.longitude.toFixed(4) }
          });
        },
        () => { this.searchQuery = 'Pune'; }
      );
    }
  }

  search(): void {
    this.router.navigate(['/find-charger'], {
      queryParams: {
        q: this.searchQuery || null,
        category: this.vehicleCategory || null,
        connector: this.connectorCode || null,
        date: this.preferredDate || null
      }
    });
  }
}
