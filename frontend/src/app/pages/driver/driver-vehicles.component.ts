import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-driver-vehicles',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="space-y-6">
      <div class="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 class="text-2xl font-bold text-[#102A43]">My Electric Vehicles</h1>
          <p class="text-sm text-[#475467]">Manage connector compatibility for accurate charger matching.</p>
        </div>
        <button type="button" (click)="showForm.set(!showForm())" class="qc-btn-primary">
          {{ showForm() ? 'Close Form' : '+ Add Vehicle' }}
        </button>
      </div>

      @if (showForm()) {
        <form (ngSubmit)="saveVehicle()" class="qc-card p-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          <div class="sm:col-span-2 lg:col-span-3">
            <label class="qc-label">Pick From Master EV Models (Optional)</label>
            <select class="qc-input" (change)="applyModel($event)">
              <option value="">-- Select EV Model to auto-fill specs --</option>
              @for (m of models(); track m.id) {
                <option [value]="m.id">{{ m.manufacturerName }} {{ m.modelName }} ({{ m.category }})</option>
              }
            </select>
          </div>
          <div><label class="qc-label">Manufacturer</label><input class="qc-input" name="mfg" [(ngModel)]="form.manufacturerName" required /></div>
          <div><label class="qc-label">Model</label><input class="qc-input" name="mod" [(ngModel)]="form.modelName" required /></div>
          <div><label class="qc-label">Registration Number</label><input class="qc-input" name="reg" [(ngModel)]="form.registrationNumber" placeholder="MH12EV1234" required /></div>
          <div>
            <label class="qc-label">Category</label>
            <select class="qc-input" name="cat" [(ngModel)]="form.category">
              <option value="CAR">Electric Car</option>
              <option value="TWO_WHEELER">2-Wheeler</option>
              <option value="THREE_WHEELER">3-Wheeler</option>
              <option value="COMMERCIAL">Commercial</option>
              <option value="BUS">Bus</option>
            </select>
          </div>
          <div><label class="qc-label">Battery (kWh)</label><input type="number" step="0.1" class="qc-input" name="bat" [(ngModel)]="batteryKwh" required /></div>
          <div><label class="qc-label">Max AC Power (kW)</label><input type="number" step="0.1" class="qc-input" name="ac" [(ngModel)]="acKw" required /></div>
          <div><label class="qc-label">Max DC Power (kW)</label><input type="number" step="0.1" class="qc-input" name="dc" [(ngModel)]="dcKw" /></div>
          <div class="sm:col-span-2">
            <label class="qc-label">Compatible Connectors</label>
            <div class="flex flex-wrap gap-2 text-xs pt-1">
              @for (c of connectors(); track c.code) {
                <label class="inline-flex items-center gap-1 rounded-full border border-[#E4E7EC] px-2.5 py-1 cursor-pointer">
                  <input type="checkbox" [checked]="selectedConnectors.includes(c.code)" (change)="toggleConn(c.code)" class="accent-[#006B4F]" />
                  {{ c.code }}
                </label>
              }
            </div>
          </div>
          <div class="sm:col-span-2 lg:col-span-3 flex justify-end gap-2">
            <button type="submit" class="qc-btn-primary">Save Vehicle</button>
          </div>
        </form>
      }

      <div class="grid gap-4 md:grid-cols-2">
        @for (v of vehicles(); track v.id) {
          <div class="qc-card p-5 space-y-3">
            <div class="flex items-start justify-between">
              <div>
                <div class="flex items-center gap-2">
                  <h3 class="font-bold text-[#102A43]">{{ v.manufacturer_name }} {{ v.model_name }}</h3>
                  @if (v.is_default) { <span class="qc-badge qc-badge-green">Default</span> }
                </div>
                <p class="text-xs text-[#475467] mt-0.5">{{ v.registration_number }} · {{ v.category }}</p>
              </div>
            </div>
            <div class="grid grid-cols-3 gap-2 rounded-lg bg-[#F5F7F9] p-3 text-xs">
              <div><span class="text-[#667085] block">Battery</span><strong>{{ fmt.kwh(v.battery_capacity_wh) }}</strong></div>
              <div><span class="text-[#667085] block">Max AC</span><strong>{{ fmt.kw(v.max_ac_power_w) }}</strong></div>
              <div><span class="text-[#667085] block">Max DC</span><strong>{{ fmt.kw(v.max_dc_power_w) }}</strong></div>
            </div>
            <div class="flex flex-wrap gap-1.5">
              @for (c of v.connectors; track c.code) {
                <span class="qc-badge qc-badge-blue">{{ c.code }}</span>
              }
            </div>
            <div class="flex gap-2 pt-2 border-t border-[#F2F4F7]">
              @if (!v.is_default) {
                <button type="button" (click)="setDefault(v.id)" class="qc-btn-secondary !py-1.5 text-xs">Set Default</button>
              }
              <button type="button" (click)="remove(v.id)" class="ml-auto text-xs font-semibold text-red-600 hover:underline">Remove</button>
            </div>
          </div>
        }
      </div>
    </div>
  `
})
export class DriverVehiclesComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly vehicles = signal<any[]>([]);
  readonly models = signal<any[]>([]);
  readonly connectors = signal<any[]>([]);
  readonly showForm = signal(false);

  form: any = { manufacturerName: '', modelName: '', category: 'CAR', registrationNumber: '', modelId: null };
  batteryKwh = 40.5;
  acKw = 7.2;
  dcKw = 50;
  selectedConnectors: string[] = ['TYPE_2_AC', 'CCS2_DC'];

  ngOnInit(): void {
    this.load();
    this.http.get<any[]>('/api/v1/vehicles/models').subscribe((m) => this.models.set(m));
    this.http.get<any[]>('/api/v1/vehicles/connectors').subscribe((c) => this.connectors.set(c));
  }

  load(): void {
    this.http.get<any[]>('/api/v1/vehicles').subscribe((v) => this.vehicles.set(v));
  }

  applyModel(ev: Event): void {
    const id = (ev.target as HTMLSelectElement).value;
    const m = this.models().find((x) => x.id === id);
    if (!m) return;
    this.form = { ...this.form, modelId: m.id, manufacturerName: m.manufacturerName, modelName: m.modelName, category: m.category };
    this.batteryKwh = m.batteryCapacityWh / 1000;
    this.acKw = m.maxAcPowerW / 1000;
    this.dcKw = m.maxDcPowerW / 1000;
    this.selectedConnectors = [...(m.compatibleConnectorCodes || [])];
  }

  toggleConn(code: string): void {
    if (this.selectedConnectors.includes(code)) {
      this.selectedConnectors = this.selectedConnectors.filter((c) => c !== code);
    } else {
      this.selectedConnectors.push(code);
    }
  }

  saveVehicle(): void {
    this.http.post('/api/v1/vehicles', {
      ...this.form,
      batteryCapacityWh: Math.round(this.batteryKwh * 1000),
      maxAcPowerW: Math.round(this.acKw * 1000),
      maxDcPowerW: Math.round(this.dcKw * 1000),
      isDefault: this.vehicles().length === 0,
      connectorCodes: this.selectedConnectors
    }).subscribe(() => {
      this.showForm.set(false);
      this.load();
    });
  }

  setDefault(id: string): void {
    this.http.post(`/api/v1/vehicles/${id}/default`, {}).subscribe(() => this.load());
  }

  remove(id: string): void {
    this.http.delete(`/api/v1/vehicles/${id}`).subscribe(() => this.load());
  }
}
