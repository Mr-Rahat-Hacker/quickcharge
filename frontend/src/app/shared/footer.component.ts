import { Component } from '@angular/core';
import { RouterModule } from '@angular/router';

@Component({
  selector: 'qc-footer',
  standalone: true,
  imports: [RouterModule],
  template: `
    <footer class="border-t border-[#E4E7EC] bg-[#102A43] text-white">
      <div class="qc-container py-14">
        <div class="grid gap-10 md:grid-cols-2 lg:grid-cols-4">
          <div>
            <div class="flex items-center gap-2.5 mb-4">
              <img src="/assets/quickcharge-logo.svg" alt="QuickCharge" class="h-9 w-9" />
              <span class="text-lg font-bold tracking-tight">QuickCharge</span>
            </div>
            <p class="text-sm text-slate-300 leading-relaxed">
              Peer-to-peer EV charging marketplace &amp; smart charging infrastructure platform built for urban, highway, and rural India.
            </p>
            <p class="mt-4 text-xs text-slate-400">
              Headquarters: Pune, Maharashtra, India<br>
              Founder: Rahat Jamal Beldar
            </p>
          </div>

          <div>
            <h4 class="text-xs font-semibold uppercase tracking-wider text-[#B7E34B] mb-4">Platform</h4>
            <ul class="space-y-2.5 text-sm text-slate-300">
              <li><a routerLink="/find-charger" class="hover:text-white transition">Find a Charger</a></li>
              <li><a routerLink="/become-a-host" class="hover:text-white transition">Become a Host</a></li>
              <li><a routerLink="/host/onboarding" class="hover:text-white transition">Host Onboarding Wizard</a></li>
              <li><a routerLink="/how-it-works" class="hover:text-white transition">How It Works</a></li>
              <li><a routerLink="/smart-charger" class="hover:text-white transition">Smart Charger Hardware</a></li>
            </ul>
          </div>

          <div>
            <h4 class="text-xs font-semibold uppercase tracking-wider text-[#B7E34B] mb-4">Solutions</h4>
            <ul class="space-y-2.5 text-sm text-slate-300">
              <li><a routerLink="/charging-solutions" class="hover:text-white transition">Residential &amp; Societies</a></li>
              <li><a routerLink="/business" class="hover:text-white transition">Highway Dhabas &amp; Hotels</a></li>
              <li><a routerLink="/business" class="hover:text-white transition">Rural Kirana &amp; Tea Stalls</a></li>
              <li><a routerLink="/business" class="hover:text-white transition">Commercial Hubs &amp; Offices</a></li>
              <li><a routerLink="/faq" class="hover:text-white transition">Frequently Asked Questions</a></li>
            </ul>
          </div>

          <div>
            <h4 class="text-xs font-semibold uppercase tracking-wider text-[#B7E34B] mb-4">Support &amp; Trust</h4>
            <ul class="space-y-2.5 text-sm text-slate-300">
              <li><a routerLink="/about" class="hover:text-white transition">About QuickCharge</a></li>
              <li><a routerLink="/contact" class="hover:text-white transition">Contact Us</a></li>
              <li><a routerLink="/support" class="hover:text-white transition">Help &amp; Safety</a></li>
              <li class="pt-2 text-xs text-slate-400">support&#64;quickcharge.in · +91-20-6700-0100 (Demo)</li>
            </ul>
          </div>
        </div>

        <div class="mt-12 flex flex-col sm:flex-row items-center justify-between gap-4 border-t border-slate-700 pt-6 text-xs text-slate-400">
          <span>&copy; 2026 QuickCharge Technologies · Pune, Maharashtra. All rights reserved.</span>
          <span>INR (&#8377;) · IST (Asia/Kolkata) · Simulated IoT &amp; Mock Payment Dev Environment</span>
        </div>
      </div>
    </footer>
  `
})
export class FooterComponent {}
