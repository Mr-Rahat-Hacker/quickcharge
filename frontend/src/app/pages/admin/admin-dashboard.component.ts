import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import * as echarts from 'echarts';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-admin-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <div class="space-y-6">
      <div>
        <h1 class="text-2xl font-bold text-[#102A43]">Executive Network Dashboard</h1>
        <p class="text-sm text-[#475467]">All figures calculated in real time from PostgreSQL 16 + PostGIS records.</p>
      </div>

      @if (data(); as d) {
        <div class="grid gap-4 grid-cols-2 lg:grid-cols-4">
          <div class="qc-card p-5"><div class="text-xs font-semibold uppercase text-[#475467]">Gross Transaction Value</div><div class="mt-2 text-2xl font-bold text-[#102A43]">{{ fmt.inr(d.kpis.gross_transaction_value_paise) }}</div><div class="mt-1 text-xs text-[#006B4F]">Platform Rev: {{ fmt.inr(d.kpis.platform_revenue_paise) }}</div></div>
          <div class="qc-card p-5"><div class="text-xs font-semibold uppercase text-[#475467]">Total Energy Delivered</div><div class="mt-2 text-2xl font-bold text-[#006B4F]">{{ fmt.kwh(d.kpis.total_energy_wh) }}</div><div class="mt-1 text-xs text-[#667085]">Active sessions: {{ d.kpis.active_sessions }}</div></div>
          <div class="qc-card p-5"><div class="text-xs font-semibold uppercase text-[#475467]">Active Stations &amp; Hosts</div><div class="mt-2 text-2xl font-bold text-[#102A43]">{{ d.kpis.active_stations }} / {{ d.kpis.total_hosts }}</div><div class="mt-1 text-xs text-amber-700">{{ d.kpis.pending_approvals }} pending approvals</div></div>
          <div class="qc-card p-5"><div class="text-xs font-semibold uppercase text-[#475467]">IoT Fleet Health</div><div class="mt-2 text-2xl font-bold text-[#102A43]">{{ d.kpis.online_devices }} <span class="text-sm font-medium text-[#006B4F]">online</span></div><div class="mt-1 text-xs text-red-600">{{ d.kpis.offline_devices }} offline · {{ d.kpis.faulted_devices }} faulted</div></div>
        </div>

        <div class="grid gap-4 grid-cols-2 lg:grid-cols-4 text-xs">
          <div class="qc-card p-4 flex justify-between"><span>Registered Users</span><strong>{{ d.kpis.total_users }}</strong></div>
          <div class="qc-card p-4 flex justify-between"><span>Pending Settlements</span><strong>{{ fmt.inr(d.kpis.pending_settlements_paise) }}</strong></div>
          <div class="qc-card p-4 flex justify-between"><span>Open Disputes</span><strong class="text-red-600">{{ d.kpis.open_disputes }}</strong></div>
          <div class="qc-card p-4 flex justify-between"><span>Anomaly Alerts (Review)</span><strong class="text-amber-700">{{ d.kpis.open_anomalies }}</strong></div>
        </div>

        <div class="grid gap-6 lg:grid-cols-3">
          <div class="lg:col-span-2 qc-card p-5">
            <h2 class="font-bold text-[#102A43] mb-3">Revenue by Corridor (INR)</h2>
            <div id="admin-corridor-chart" class="h-64 w-full"></div>
          </div>
          <div class="qc-card p-5">
            <h2 class="font-bold text-[#102A43] mb-3">Device Fleet Status</h2>
            <div id="admin-device-chart" class="h-64 w-full"></div>
          </div>
        </div>
      }
    </div>
  `
})
export class AdminDashboardComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly data = signal<any>(null);

  ngOnInit(): void {
    this.http.get<any>('/api/v1/admin/dashboard').subscribe((res) => {
      this.data.set(res);
      setTimeout(() => {
        const cEl = document.getElementById('admin-corridor-chart');
        if (cEl) {
          const ch = echarts.init(cEl);
          const rows = res.revenueByCorridor || [];
          ch.setOption({
            tooltip: { trigger: 'axis' },
            grid: { left: 55, right: 20, top: 20, bottom: 30 },
            xAxis: { type: 'category', data: rows.map((r: any) => r.name || 'Other') },
            yAxis: { type: 'value', name: 'INR' },
            series: [
              { name: 'GTV', type: 'bar', data: rows.map((r: any) => Math.round(r.gtv_paise / 100)), itemStyle: { color: '#102A43', borderRadius: [5, 5, 0, 0] } },
              { name: 'Platform Revenue', type: 'bar', data: rows.map((r: any) => Math.round(r.revenue_paise / 100)), itemStyle: { color: '#006B4F', borderRadius: [5, 5, 0, 0] } }
            ]
          });
        }
        const dEl = document.getElementById('admin-device-chart');
        if (dEl) {
          const ch = echarts.init(dEl);
          const mapColor: Record<string, string> = { ONLINE: '#006B4F', OFFLINE: '#667085', FAULTED: '#DC2626' };
          ch.setOption({
            tooltip: { trigger: 'item' },
            series: [{
              type: 'pie', radius: ['48%', '74%'],
              data: (res.deviceStatusCounts || []).map((x: any) => ({
                name: x.name, value: x.value, itemStyle: { color: mapColor[x.name] || '#2563EB' }
              }))
            }]
          });
        }
      }, 100);
    });
  }
}
