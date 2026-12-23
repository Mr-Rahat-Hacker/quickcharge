import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { HeaderComponent } from '../../shared/header.component';
import { FooterComponent } from '../../shared/footer.component';

@Component({
  selector: 'qc-info-page',
  standalone: true,
  imports: [CommonModule, RouterModule, HeaderComponent, FooterComponent],
  template: `
    <qc-header />
    <section class="bg-[#102A43] text-white py-14">
      <div class="qc-container">
        <p class="text-xs font-semibold uppercase tracking-wider text-[#B7E34B]">{{ content().eyebrow }}</p>
        <h1 class="mt-2 text-3xl sm:text-4xl font-bold">{{ content().title }}</h1>
        <p class="mt-3 max-w-2xl text-slate-300 text-sm sm:text-base">{{ content().subtitle }}</p>
        <div class="mt-6 flex gap-3">
          <a [routerLink]="content().ctaLink" class="qc-btn-primary !bg-[#B7E34B] !text-[#102A43]">{{ content().ctaLabel }}</a>
          <a routerLink="/find-charger" class="qc-btn-secondary !border-white/30 !bg-white/10 !text-white">Explore Map</a>
        </div>
      </div>
    </section>

    <section class="py-14 bg-white">
      <div class="qc-container space-y-10">
        @if (content().image) {
          <img [src]="content().image" [alt]="content().title" class="h-80 w-full rounded-xl object-cover border border-[#E4E7EC]" />
        }
        <div class="grid gap-6 md:grid-cols-3">
          @for (c of content().cards; track c.title) {
            <div class="qc-card p-6">
              <h3 class="font-bold text-[#102A43] mb-2">{{ c.title }}</h3>
              <p class="text-sm text-[#475467] leading-relaxed">{{ c.body }}</p>
            </div>
          }
        </div>
      </div>
    </section>
    <qc-footer />
  `
})
export class InfoPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  readonly content = signal<any>(PAGES['about']);

  ngOnInit(): void {
    this.route.data.subscribe((d) => {
      const key = d['page'] || 'about';
      this.content.set(PAGES[key] || PAGES['about']);
    });
  }
}

const PAGES: Record<string, any> = {
  'become-a-host': {
    eyebrow: 'Earn With Your Space',
    title: 'Turn Idle Parking Into Monthly EV Income',
    subtitle: 'Join homeowners, highway dhabas, kirana stores, hotels, and societies across Pune & Maharashtra.',
    image: '/assets/images/highway-dhaba.jpg',
    ctaLabel: 'Launch 9-Step Host Onboarding',
    ctaLink: '/host/onboarding',
    cards: [
      { title: 'Bring Your Own Charger', body: 'Register approved AC/DC EVSE equipment, verify electrical safety, and start accepting bookings.' },
      { title: 'Request QuickCharge Installation', body: 'Need hardware? Request site survey, sanctioned load check, and certified installation dispatch.' },
      { title: 'Transparent Payouts', body: 'Receive automated meter-based revenue calculations with clear commission ledger and scheduled bank/UPI settlements.' }
    ]
  },
  'charging-solutions': {
    eyebrow: 'Solutions',
    title: 'EV Charging Built for Homes, Highways & Villages',
    subtitle: 'Modular AC and DC charging infrastructure designed for Indian power grids and connectivity realities.',
    image: '/assets/images/urban-society.jpg',
    ctaLabel: 'Become a Host',
    ctaLink: '/host/onboarding',
    cards: [
      { title: 'Residential & Societies', body: 'Shared bay scheduling, member access rules, and individual session billing for apartment societies.' },
      { title: 'Highway Hospitality', body: 'High-utilization 22kW AC and 60kW DC fast charging bays at dhabas, restaurants, and toll plazas.' },
      { title: 'Rural Entrepreneurship', body: 'Offline-buffered 3.3kW/7.4kW smart points for kirana stores, tea stalls, and agro farms.' }
    ]
  },
  'smart-charger': {
    eyebrow: 'Hardware & IoT',
    title: 'Smart Charger Architecture & MQTT Telemetry',
    subtitle: 'Prepared for simulated MQTT devices today, with clean adapter interfaces for ESP32, OCPP 1.6J, and OCPP 2.0.1 hardware.',
    image: '/assets/images/smart-wallbox.jpg',
    ctaLabel: 'Explore Live Network',
    ctaLink: '/find-charger',
    cards: [
      { title: 'Live Meter Telemetry', body: 'Periodic cumulative watt-hour meter readings, voltage, current, and temperature over MQTT + WebSocket.' },
      { title: 'Offline Event Buffering', body: 'Persistent local SQLite event queue on the virtual charger prevents billing loss during rural internet drops.' },
      { title: 'Anomaly Safeguards', body: 'Automatic duplicate event skipping and unexpected meter reset flags for transparent manual review.' }
    ]
  },
  'business': {
    eyebrow: 'For Business',
    title: 'Enterprise Hubs, Fleets & Commercial Partners',
    subtitle: 'Deploy managed EV charging across IT parks, malls, hotels, and logistics depots in Maharashtra.',
    image: '/assets/images/commercial-hub.jpg',
    ctaLabel: 'Contact Sales',
    ctaLink: '/contact',
    cards: [
      { title: 'Multi-Station ERP Control', body: 'Centralized pricing, utilization charts, device health monitoring, and settlement reconciliation.' },
      { title: 'CSV & PDF Reporting', body: 'Export transaction logs and meter-verified PDF invoices for accounting and GST compliance.' },
      { title: 'Role-Based Governance', body: 'Dedicated portals for Operations Admins, Finance Executives, Field Verifiers, and Technicians.' }
    ]
  },
  'how-it-works': {
    eyebrow: 'Platform Workflow',
    title: 'How QuickCharge Connects Drivers & Hosts',
    subtitle: 'Every charging session is tracked from reservation to settlement with full meter transparency.',
    image: '/assets/images/hero-pune-ev.jpg',
    ctaLabel: 'Find a Charger',
    ctaLink: '/find-charger',
    cards: [
      { title: '1. PostGIS Discovery & Booking', body: 'Search by connector compatibility and book overlap-protected slots with locked pricing.' },
      { title: '2. QR Check-In & Live Telemetry', body: 'Start charging via QR check-in and monitor real-time kWh, power, and running cost.' },
      { title: '3. Verified Billing & Split', body: 'Cumulative Wh delta calculates exact INR bill, platform commission, and host payable.' }
    ]
  },
  'about': {
    eyebrow: 'About QuickCharge',
    title: 'Building India’s Trusted Peer-to-Peer EV Network',
    subtitle: 'Founded by Rahat Jamal Beldar. Launching first in Pune, Pimpri-Chinchwad, Pune–Mumbai & Pune–Nashik corridors.',
    image: '/assets/images/rural-kirana.jpg',
    ctaLabel: 'Explore Charging Map',
    ctaLink: '/find-charger',
    cards: [
      { title: 'Our Mission', body: 'Eliminate EV range anxiety by unlocking safe, verified charging spaces in every neighborhood, highway, and village.' },
      { title: 'Transparency First', body: 'Integer paise accounting, watt-hour metering, append-only audit logs, and consistent invoices for drivers and hosts.' },
      { title: 'Designed for Resilience', body: 'Angular PWA shell caching and persistent IoT offline queues keep operations smooth even on weak rural networks.' }
    ]
  },
  'faq': {
    eyebrow: 'Help Center',
    title: 'Frequently Asked Questions',
    subtitle: 'Everything you need to know about charging, hosting, verification, and payments on QuickCharge.',
    image: '',
    ctaLabel: 'Contact Support',
    ctaLink: '/support',
    cards: [
      { title: 'Is my car compatible?', body: 'QuickCharge validates your vehicle’s exact connector list (Type 2, CCS2, Bharat AC-001, LECCS) before allowing a booking.' },
      { title: 'How are hosts verified?', body: 'Every station goes through document review and on-site field inspection covering GPS, parking, earthing, and MCB ratings.' },
      { title: 'Is this using real money?', body: 'No. This development release runs on a Mock Payment Gateway and simulated MQTT virtual EV chargers.' }
    ]
  }
};
