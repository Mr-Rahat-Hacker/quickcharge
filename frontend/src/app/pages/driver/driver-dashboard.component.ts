import { Component, OnInit, AfterViewInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import * as echarts from 'echarts';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-driver-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <div class="space-y-6">
      <div class="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 class="text-2xl font-bold text-[#102A43]">Driver Dashboard</h1>
          <p class="text-sm text-[#475467]">Live overview computed directly from your PostgreSQL charging records.</p>
        </div>
        <a routerLink="/find-charger" class="qc-btn-primary">Reserve a Charger</a>
      </div>

      @if (data(); as d) {
        <div class="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <div class="qc-card p-5">
            <div class="text-xs font-semibold uppercase text-[#475467]">Total Energy Consumed</div>
            <div class="mt-2 text-2xl font-bold text-[#102A43]">{{ fmt.kwh(d.stats.total_energy_wh) }}</div>
            <div class="mt-1 text-xs text-[#006B4F]">{{ d.stats.completed_sessions }} completed sessions</div>
          </div>
          <div class="qc-card p-5">
            <div class="text-xs font-semibold uppercase text-[#475467]">Total Expenditure</div>
            <div class="mt-2 text-2xl font-bold text-[#102A43]">{{ fmt.inr(d.stats.total_spent_paise) }}</div>
            <div class="mt-1 text-xs text-[#475467]">This month: {{ fmt.inr(d.stats.monthly_spent_paise) }}</div>
          </div>
          <div class="qc-card p-5">
            <div class="text-xs font-semibold uppercase text-[#475467]">Upcoming Reservations</div>
            <div class="mt-2 text-2xl font-bold text-[#006B4F]">{{ d.stats.upcoming_bookings }}</div>
            <a routerLink="/driver/bookings" class="mt-1 block text-xs text-[#006B4F] hover:underline">Manage QR check-in &rarr;</a>
          </div>
          <div class="qc-card p-5">
            <div class="text-xs font-semibold uppercase text-[#475467]">Saved Vehicles</div>
            <div class="mt-2 text-2xl font-bold text-[#102A43]">{{ d.stats.saved_vehicles }}</div>
            <div class="mt-1 text-xs text-[#475467]">{{ d.stats.favourites_count }} favourite stations</div>
          </div>
        </div>

        @if (d.activeSessions?.length) {
          <div class="rounded-xl border border-[#006B4F]/30 bg-[#E8F4F0] p-5 flex flex-wrap items-center justify-between gap-4">
            <div>
              <span class="qc-badge qc-badge-green mb-1">Active Charging Session</span>
              <h3 class="font-bold text-[#102A43]">{{ d.activeSessions[0].station_name }} ({{ d.activeSessions[0].session_reference }})</h3>
              <p class="text-xs text-[#344054]">{{ fmt.kwh(d.activeSessions[0].energy_consumed_wh) }} · {{ fmt.inr(d.activeSessions[0].gross_amount_paise) }} · Est. {{ d.activeSessions[0].estimated_soc_current }}%</p>
            </div>
            <a [routerLink]="['/driver/charging', d.activeSessions[0].id]" class="qc-btn-primary">Open Live Monitor</a>
          </div>
        }

        <div class="grid gap-6 lg:grid-cols-2">
          <div class="qc-card p-5">
            <h2 class="font-bold text-[#102A43] mb-3">Monthly Energy Consumption (kWh)</h2>
            <div id="driver-energy-chart" class="h-60 w-full"></div>
          </div>

          <div class="qc-card p-5">
            <div class="flex items-center justify-between mb-3">
              <h2 class="font-bold text-[#102A43]">Recent Transactions</h2>
              <a routerLink="/driver/payments" class="text-xs font-semibold text-[#006B4F] hover:underline">View all</a>
            </div>
            <div class="overflow-x-auto">
              <table class="qc-table">
                <thead><tr><th>Station</th><th>Energy</th><th>Amount</th><th>Status</th></tr></thead>
                <tbody>
                  @for (p of d.recentPayments; track p.id) {
                    <tr>
                      <td class="font-medium">{{ p.station_name || 'EV Session' }}</td>
                      <td>{{ fmt.kwh(p.energy_consumed_wh) }}</td>
                      <td class="font-semibold">{{ fmt.inr(p.gross_amount_paise) }}</td>
                      <td><span [class]="fmt.statusBadgeClass(p.status)">{{ p.status }}</span></td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          </div>
        </div>
      }
    </div>
  `
})
export class DriverDashboardComponent implements OnInit, AfterViewInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly data = signal<any>(null);

  ngOnInit(): void {
    this.http.get<any>('/api/v1/drivers/dashboard').subscribe({
      next: (res) => {
        this.data.set(res);
        setTimeout(() => this.renderChart(res.monthlyTrend || []), 100);
      }
    });
  }

  ngAfterViewInit(): void {}

  private renderChart(trend: any[]): void {
    const el = document.getElementById('driver-energy-chart');
    if (!el) return;
    const chart = echarts.init(el);
    chart.setOption({
      grid: { left: 40, right: 16, top: 20, bottom: 30 },
      tooltip: { trigger: 'axis' },
      xAxis: { type: 'category', data: trend.length ? trend.map((t) => t.label) : ['No Data'] },
      yAxis: { type: 'value', name: 'kWh' },
      series: [{
        type: 'bar',
        data: trend.length ? trend.map((t) => Number((t.energy_wh / 1000).toFixed(2))) : [0],
        itemStyle: { color: '#006B4F', borderRadius: [6, 6, 0, 0] }
      }]
    });
  }
}
