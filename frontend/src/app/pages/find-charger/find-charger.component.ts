import { Component, AfterViewInit, OnDestroy, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { HttpClient, HttpParams } from '@angular/common/http';
import * as L from 'leaflet';
import { HeaderComponent } from '../../shared/header.component';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-find-charger',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, HeaderComponent],
  template: `
    <qc-header />

    <div class="flex flex-col lg:flex-row h-[calc(100vh-4rem)] overflow-hidden bg-[#F5F7F9]">
      <!-- Mobile List/Map Toggle -->
      <div class="flex lg:hidden border-b border-[#E4E7EC] bg-white p-2 gap-2">
        <button type="button" (click)="mobileView.set('list')" [class]="mobileView() === 'list' ? 'qc-btn-primary flex-1 !py-1.5' : 'qc-btn-secondary flex-1 !py-1.5'">
          List ({{ stations().length }})
        </button>
        <button type="button" (click)="switchMobileMap()" [class]="mobileView() === 'map' ? 'qc-btn-primary flex-1 !py-1.5' : 'qc-btn-secondary flex-1 !py-1.5'">
          Map View
        </button>
      </div>

      <!-- Left Panel: Search, Filters & Results -->
      <aside [class.hidden]="mobileView() === 'map'" class="w-full lg:w-[440px] xl:w-[480px] shrink-0 flex flex-col border-r border-[#E4E7EC] bg-white h-full overflow-hidden lg:!flex">
        <div class="p-4 border-b border-[#E4E7EC] space-y-3">
          <div class="flex gap-2">
            <input class="qc-input" [(ngModel)]="query" (keyup.enter)="fetchStations()" placeholder="Search Pune area, station or highway..." />
            <button type="button" (click)="fetchStations()" class="qc-btn-primary !px-4 shrink-0">Search</button>
          </div>
          <div class="grid grid-cols-2 sm:grid-cols-3 gap-2">
            <select class="qc-input !py-1.5 text-xs" [(ngModel)]="connector" (change)="fetchStations()">
              <option value="">All Connectors</option>
              <option value="TYPE_2_AC">Type 2 AC</option>
              <option value="CCS2_DC">CCS2 DC</option>
              <option value="BHARAT_AC001">Bharat AC-001</option>
              <option value="ATHER_LECCS">LECCS (2W)</option>
            </select>
            <select class="qc-input !py-1.5 text-xs" [(ngModel)]="currentType" (change)="fetchStations()">
              <option value="">AC &amp; DC</option>
              <option value="AC">AC Only</option>
              <option value="DC">DC Fast</option>
            </select>
            <select class="qc-input !py-1.5 text-xs col-span-2 sm:col-span-1" [(ngModel)]="corridor" (change)="fetchStations()">
              <option value="">All Corridors</option>
              <option value="Pune Metro">Pune Metro</option>
              <option value="Pune-Mumbai Highway">Pune-Mumbai Hwy</option>
              <option value="Pune-Nashik Highway">Pune-Nashik Hwy</option>
              <option value="Rural Pune">Rural Pune</option>
            </select>
          </div>
          <div class="flex flex-wrap gap-2 text-xs">
            <label class="inline-flex items-center gap-1.5 rounded-full border border-[#E4E7EC] px-2.5 py-1 cursor-pointer hover:bg-[#F5F7F9]">
              <input type="checkbox" [(ngModel)]="availableNow" (change)="fetchStations()" class="accent-[#006B4F]" /> Available Now
            </label>
            <label class="inline-flex items-center gap-1.5 rounded-full border border-[#E4E7EC] px-2.5 py-1 cursor-pointer hover:bg-[#F5F7F9]">
              <input type="checkbox" [(ngModel)]="open24x7" (change)="fetchStations()" class="accent-[#006B4F]" /> Open 24x7
            </label>
            <label class="inline-flex items-center gap-1.5 rounded-full border border-[#E4E7EC] px-2.5 py-1 cursor-pointer hover:bg-[#F5F7F9]">
              <input type="checkbox" [(ngModel)]="hasSolar" (change)="fetchStations()" class="accent-[#006B4F]" /> Solar
            </label>
            <button type="button" (click)="searchThisArea()" class="ml-auto font-semibold text-[#006B4F] hover:underline">
              Search this area
            </button>
          </div>
        </div>

        <div class="px-4 py-2 bg-[#F5F7F9] border-b border-[#E4E7EC] flex items-center justify-between text-xs text-[#475467]">
          <span><strong class="text-[#102A43]">{{ stations().length }}</strong> stations found via PostGIS spatial search</span>
          <div class="flex items-center gap-2">
            <span class="inline-flex items-center gap-1"><span class="h-2 w-2 rounded-full bg-[#006B4F]"></span>Free</span>
            <span class="inline-flex items-center gap-1"><span class="h-2 w-2 rounded-full bg-orange-500"></span>Busy</span>
            <span class="inline-flex items-center gap-1"><span class="h-2 w-2 rounded-full bg-red-600"></span>Fault</span>
          </div>
        </div>

        <div class="flex-1 overflow-y-auto divide-y divide-[#F2F4F7]">
          @if (loading()) {
            <div class="p-8 text-center text-sm text-[#475467]">Loading nearby stations from PostgreSQL PostGIS...</div>
          } @else if (stations().length === 0) {
            <div class="p-8 text-center text-sm text-[#475467]">No charging stations match your filters. Try expanding search radius.</div>
          } @else {
            @for (s of stations(); track s.id) {
              <div
                (click)="focusStation(s)"
                [class.bg-[#E8F4F0]/60]="selectedId() === s.id"
                class="p-4 cursor-pointer hover:bg-[#F9FAFB] transition"
              >
                <div class="flex items-start justify-between gap-2">
                  <div>
                    <h3 class="font-semibold text-sm text-[#102A43]">{{ s.name }}</h3>
                    <p class="text-xs text-[#475467] mt-0.5">{{ s.area }}, {{ s.city }} · {{ s.distanceKm }} km</p>
                  </div>
                  <span [class]="fmt.statusBadgeClass(s.markerStatus)">{{ s.markerStatus }}</span>
                </div>
                <div class="mt-2.5 flex items-center justify-between text-xs">
                  <div class="font-semibold text-[#102A43]">
                    {{ fmt.inr(s.baseTariffPaisePerKwh) }}/kWh
                    <span class="font-normal text-[#475467]">· {{ s.availablePorts }}/{{ s.totalPorts }} free · {{ fmt.kw(s.maxPowerW) }}</span>
                  </div>
                  <a [routerLink]="['/stations', s.id]" (click)="$event.stopPropagation()" class="font-semibold text-[#006B4F] hover:underline">
                    Details &amp; Book &rarr;
                  </a>
                </div>
                @if (s.locationMasked) {
                  <p class="mt-1 text-[11px] text-[#667085]">Private residential host · Approximate area pin shown</p>
                }
              </div>
            }
          }
        </div>
      </aside>

      <!-- Right Panel: Real Leaflet Interactive Map -->
      <main [class.hidden]="mobileView() === 'list'" class="relative flex-1 h-full lg:!block">
        <div id="qc-leaflet-map" class="h-full w-full"></div>

        @if (selectedStation()) {
          <div class="absolute bottom-4 left-4 right-4 sm:left-auto sm:right-4 sm:w-80 z-[500] qc-card p-4 shadow-xl">
            <div class="flex items-start justify-between gap-2">
              <div>
                <h4 class="font-bold text-sm text-[#102A43]">{{ selectedStation().name }}</h4>
                <p class="text-xs text-[#475467]">{{ selectedStation().area }}, {{ selectedStation().city }}</p>
              </div>
              <button type="button" (click)="selectedStation.set(null)" class="text-slate-400 hover:text-slate-700 text-lg leading-none">&times;</button>
            </div>
            <div class="mt-3 flex items-center justify-between text-xs">
              <span [class]="fmt.statusBadgeClass(selectedStation().markerStatus)">{{ selectedStation().markerStatus }}</span>
              <span class="font-bold text-[#102A43]">{{ fmt.inr(selectedStation().baseTariffPaisePerKwh) }}/kWh</span>
            </div>
            <div class="mt-3 flex gap-2">
              <a [routerLink]="['/stations', selectedStation().id]" class="qc-btn-primary flex-1 !py-2 text-xs">View &amp; Book</a>
              <a [href]="'https://www.google.com/maps/dir/?api=1&destination=' + selectedStation().latitude + ',' + selectedStation().longitude"
                 target="_blank" rel="noopener" class="qc-btn-secondary !py-2 text-xs">Navigate</a>
            </div>
          </div>
        }
      </main>
    </div>
  `
})
export class FindChargerComponent implements AfterViewInit, OnDestroy {
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute);
  readonly fmt = inject(FormatService);

  private map?: L.Map;
  private markerLayer?: L.LayerGroup;

  readonly stations = signal<any[]>([]);
  readonly loading = signal<boolean>(true);
  readonly selectedId = signal<string | null>(null);
  readonly selectedStation = signal<any | null>(null);
  readonly mobileView = signal<'list' | 'map'>('list');

  query = '';
  connector = '';
  currentType = '';
  corridor = '';
  availableNow = false;
  open24x7 = false;
  hasSolar = false;
  centerLat = 18.5904;
  centerLng = 73.7997;

  ngAfterViewInit(): void {
    this.route.queryParams.subscribe((params) => {
      if (params['q']) this.query = params['q'];
      if (params['connector']) this.connector = params['connector'];
      if (params['lat']) this.centerLat = Number(params['lat']);
      if (params['lng']) this.centerLng = Number(params['lng']);
      this.initMap();
      this.fetchStations();
    });
  }

  ngOnDestroy(): void {
    this.map?.remove();
  }

  private initMap(): void {
    if (this.map) return;
    const container = document.getElementById('qc-leaflet-map');
    if (!container) return;
    this.map = L.map(container).setView([this.centerLat, this.centerLng], 11);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap contributors',
      maxZoom: 19
    }).addTo(this.map);
    this.markerLayer = L.layerGroup().addTo(this.map);
    setTimeout(() => this.map?.invalidateSize(), 200);
  }

  switchMobileMap(): void {
    this.mobileView.set('map');
    setTimeout(() => this.map?.invalidateSize(), 150);
  }

  searchThisArea(): void {
    if (this.map) {
      const c = this.map.getCenter();
      this.centerLat = c.lat;
      this.centerLng = c.lng;
    }
    this.fetchStations();
  }

  fetchStations(): void {
    this.loading.set(true);
    let params = new HttpParams()
      .set('lat', this.centerLat)
      .set('lng', this.centerLng)
      .set('radiusKm', '80')
      .set('size', '60');
    if (this.query.trim()) params = params.set('q', this.query.trim());
    if (this.connector) params = params.set('connector', this.connector);
    if (this.currentType) params = params.set('currentType', this.currentType);
    if (this.corridor) params = params.set('corridor', this.corridor);
    if (this.availableNow) params = params.set('availableNow', 'true');
    if (this.open24x7) params = params.set('open24x7', 'true');
    if (this.hasSolar) params = params.set('hasSolar', 'true');

    this.http.get<any>('/api/v1/stations', { params }).subscribe({
      next: (res) => {
        const list = res.items || [];
        this.stations.set(list);
        this.loading.set(false);
        this.renderMarkers(list);
      },
      error: () => this.loading.set(false)
    });
  }

  private renderMarkers(list: any[]): void {
    if (!this.map || !this.markerLayer) return;
    this.markerLayer.clearLayers();
    const bounds: L.LatLngExpression[] = [];

    for (const s of list) {
      const color = this.markerColor(s.markerStatus);
      const icon = L.divIcon({
        className: 'qc-custom-div-icon',
        html: `<div class="qc-marker-pin" style="background:${color}">&#9889;</div>`,
        iconSize: [30, 30],
        iconAnchor: [15, 15]
      });
      const marker = L.marker([s.latitude, s.longitude], { icon })
        .addTo(this.markerLayer)
        .on('click', () => {
          this.selectedId.set(s.id);
          this.selectedStation.set(s);
        });
      marker.bindTooltip(`${s.name} · ₹${(s.baseTariffPaisePerKwh / 100).toFixed(0)}/kWh`);
      bounds.push([s.latitude, s.longitude]);
    }
    if (bounds.length > 0) {
      this.map.fitBounds(bounds as L.LatLngBoundsExpression, { padding: [36, 36], maxZoom: 14 });
    }
  }

  focusStation(s: any): void {
    this.selectedId.set(s.id);
    this.selectedStation.set(s);
    if (this.map) {
      this.map.setView([s.latitude, s.longitude], 14, { animate: true });
    }
  }

  private markerColor(status: string): string {
    switch (status) {
      case 'AVAILABLE': return '#006B4F';
      case 'OCCUPIED': return '#F97316';
      case 'RESERVED': return '#2563EB';
      case 'FAULT': return '#DC2626';
      default: return '#667085';
    }
  }
}
