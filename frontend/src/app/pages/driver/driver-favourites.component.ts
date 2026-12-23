import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-driver-favourites',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <div class="space-y-6">
      <h1 class="text-2xl font-bold text-[#102A43]">Favourite Charging Stations</h1>
      <div class="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        @for (s of items(); track s.id) {
          <a [routerLink]="['/stations', s.id]" class="qc-card overflow-hidden hover:border-[#006B4F] transition">
            <img [src]="s.primary_image_url || '/assets/images/smart-wallbox.jpg'" class="h-40 w-full object-cover" />
            <div class="p-4">
              <h3 class="font-bold text-[#102A43]">{{ s.name }}</h3>
              <p class="text-xs text-[#475467]">{{ s.area }}, {{ s.city }}</p>
              <div class="mt-2 flex justify-between text-xs font-semibold">
                <span class="text-[#006B4F]">{{ fmt.inr(s.base_tariff_paise_per_kwh) }}/kWh</span>
                <span>{{ s.available_ports }} ports free</span>
              </div>
            </div>
          </a>
        } @empty {
          <p class="text-sm text-[#475467]">No saved stations yet. Browse the map to add favourites.</p>
        }
      </div>
    </div>
  `
})
export class DriverFavouritesComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly items = signal<any[]>([]);
  ngOnInit(): void { this.http.get<any[]>('/api/v1/stations/favourites').subscribe((f) => this.items.set(f)); }
}
