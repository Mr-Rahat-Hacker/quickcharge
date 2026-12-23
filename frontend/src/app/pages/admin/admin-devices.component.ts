import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-admin-devices',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="space-y-6">
      <div class="flex items-center justify-between">
        <h1 class="text-2xl font-bold text-[#102A43]">Live Charger Device Monitoring</h1>
        <a href="/simulator/" target="_blank" class="qc-btn-primary !py-2 text-xs">Open Virtual Simulator Panel &nearr;</a>
      </div>
      <div class="qc-card overflow-x-auto">
        <table class="qc-table">
          <thead><tr><th>Device ID</th><th>Station</th><th>Model / Power</th><th>Meter (kWh)</th><th>Temp</th><th>Protocol</th><th>Status</th></tr></thead>
          <tbody>
            @for (d of devices(); track d.id) {
              <tr>
                <td class="font-mono text-xs font-semibold">{{ d.device_code }}</td>
                <td><div class="font-medium">{{ d.station_name }}</div><div class="text-xs text-[#667085]">{{ d.station_area }}</div></td>
                <td class="text-xs">{{ d.model }} · {{ fmt.kw(d.rated_power_w) }}</td>
                <td class="font-mono text-xs">{{ (d.last_meter_wh / 1000).toFixed(2) }}</td>
                <td class="text-xs">{{ d.temperature_c }}°C</td>
                <td class="text-xs">{{ d.protocol }}</td>
                <td><span [class]="fmt.statusBadgeClass(d.online_status)">{{ d.online_status }}</span></td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `
})
export class AdminDevicesComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly devices = signal<any[]>([]);
  ngOnInit(): void { this.http.get<any[]>('/api/v1/admin/devices').subscribe((d) => this.devices.set(d)); }
}
