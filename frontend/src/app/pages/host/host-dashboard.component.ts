import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import * as echarts from 'echarts';
import { FormatService } from '../../core/format.service';

@Component({
  selector: 'qc-host-dashboard',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="space-y-6">
      <h1 class="text-2xl font-bold text-[#102A43]">Host Earnings &amp; Operations</h1>
      @if (data(); as d) {
        <div class="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <div class="qc-card p-5"><div class="text-xs font-semibold uppercase text-[#475467]">Total Net Earnings</div><div class="mt-2 text-2xl font-bold text-[#006B4F]">{{ fmt.inr(d.kpis.total_revenue_paise) }}</div></div>
          <div class="qc-card p-5"><div class="text-xs font-semibold uppercase text-[#475467]">Pending Settlement</div><div class="mt-2 text-2xl font-bold text-[#102A43]">{{ fmt.inr(d.kpis.pending_settlement_paise) }}</div></div>
          <div class="qc-card p-5"><div class="text-xs font-semibold uppercase text-[#475467]">Energy Delivered</div><div class="mt-2 text-2xl font-bold text-[#102A43]">{{ fmt.kwh(d.kpis.total_energy_wh) }}</div><div class="text-xs text-[#667085]">{{ d.kpis.total_sessions }} sessions hosted</div></div>
          <div class="qc-card p-5"><div class="text-xs font-semibold uppercase text-[#475467]">Settled Payouts</div><div class="mt-2 text-2xl font-bold text-[#102A43]">{{ fmt.inr(d.kpis.successful_settlements_paise) }}</div></div>
        </div>

        <div class="qc-card p-5">
          <h2 class="font-bold text-[#102A43] mb-3">Daily Net Earnings Trend (INR)</h2>
          <div id="host-earnings-chart" class="h-64 w-full"></div>
        </div>

        <div class="qc-card overflow-x-auto">
          <table class="qc-table">
            <thead><tr><th>Station</th><th>Area</th><th>Tariff</th><th>Sessions</th><th>Energy</th><th>Net Earnings</th><th>Status</th></tr></thead>
            <tbody>
              @for (s of d.stationPerformance; track s.id) {
                <tr>
                  <td class="font-semibold">{{ s.name }}</td>
                  <td class="text-xs">{{ s.area }}</td>
                  <td class="text-xs">{{ fmt.inr(s.base_tariff_paise_per_kwh) }}/kWh</td>
                  <td>{{ s.sessions }}</td>
                  <td>{{ fmt.kwh(s.energy_wh) }}</td>
                  <td class="font-bold text-[#006B4F]">{{ fmt.inr(s.net_earnings_paise) }}</td>
                  <td><span [class]="fmt.statusBadgeClass(s.status)">{{ s.status }}</span></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }
    </div>
  `
})
export class HostDashboardComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly fmt = inject(FormatService);
  readonly data = signal<any>(null);

  ngOnInit(): void {
    this.http.get<any>('/api/v1/hosts/dashboard').subscribe((res) => {
      this.data.set(res);
      setTimeout(() => {
        const el = document.getElementById('host-earnings-chart');
        if (!el) return;
        const chart = echarts.init(el);
        const trend = res.dailyEarnings || [];
        chart.setOption({
          grid: { left: 50, right: 20, top: 20, bottom: 30 },
          tooltip: { trigger: 'axis' },
          xAxis: { type: 'category', data: trend.length ? trend.map((x: any) => x.label) : ['No Data'] },
          yAxis: { type: 'value', name: 'INR' },
          series: [{ type: 'line', smooth: true, areaStyle: { color: 'rgba(0,107,79,0.12)' }, lineStyle: { color: '#006B4F', width: 2.5 }, data: trend.length ? trend.map((x: any) => (x.earnings_paise / 100).toFixed(2)) : [0] }]
        });
      }, 100);
    });
  }
}
