import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { HeaderComponent } from '../../shared/header.component';
import { FooterComponent } from '../../shared/footer.component';

@Component({
  selector: 'qc-contact',
  standalone: true,
  imports: [CommonModule, FormsModule, HeaderComponent, FooterComponent],
  template: `
    <qc-header />
    <section class="py-14 bg-[#F5F7F9] min-h-[70vh]">
      <div class="qc-container max-w-4xl">
        <div class="grid gap-8 md:grid-cols-5">
          <div class="md:col-span-2 space-y-4">
            <p class="text-xs font-semibold uppercase tracking-wider text-[#006B4F]">QuickCharge Pune</p>
            <h1 class="text-3xl font-bold text-[#102A43]">Contact &amp; Support</h1>
            <p class="text-sm text-[#475467]">Questions about host onboarding, charging compatibility, or fleet hubs? Reach our team directly.</p>
            <div class="qc-card p-4 text-xs space-y-2 text-[#344054]">
              <div><strong>Email:</strong> support&#64;quickcharge.in</div>
              <div><strong>Phone:</strong> +91-20-6700-0100 (Demo)</div>
              <div><strong>Office:</strong> Shivajinagar, Pune, Maharashtra 411005</div>
              <div><strong>Hours:</strong> 9:00 AM – 8:00 PM IST</div>
            </div>
          </div>

          <div class="md:col-span-3 qc-card p-6 sm:p-8">
            @if (submittedRef()) {
              <div class="rounded-lg border border-green-200 bg-green-50 p-4 text-sm text-[#006B4F]">
                <strong>Inquiry Received ({{ submittedRef() }})</strong><br>
                Thank you for reaching out. Our Pune support team will respond shortly.
              </div>
            } @else {
              <form (ngSubmit)="submit()" class="space-y-4">
                <div><label class="qc-label">Full Name</label><input class="qc-input" name="name" [(ngModel)]="name" required /></div>
                <div class="grid sm:grid-cols-2 gap-3">
                  <div><label class="qc-label">Email</label><input type="email" class="qc-input" name="email" [(ngModel)]="email" required /></div>
                  <div><label class="qc-label">Phone</label><input class="qc-input" name="phone" [(ngModel)]="phone" /></div>
                </div>
                <div>
                  <label class="qc-label">Topic</label>
                  <select class="qc-input" name="topic" [(ngModel)]="topic">
                    <option value="GENERAL">General Inquiry</option>
                    <option value="HOST">Become a Charging Host</option>
                    <option value="BUSINESS">Business &amp; Fleet</option>
                    <option value="SUPPORT">Charging Issue</option>
                  </select>
                </div>
                <div><label class="qc-label">Message</label><textarea class="qc-input" rows="4" name="message" [(ngModel)]="message" required></textarea></div>
                <button type="submit" class="qc-btn-primary w-full">Send Message</button>
              </form>
            }
          </div>
        </div>
      </div>
    </section>
    <qc-footer />
  `
})
export class ContactComponent {
  private readonly http = inject(HttpClient);
  name = '';
  email = '';
  phone = '';
  topic = 'GENERAL';
  message = '';
  readonly submittedRef = signal('');

  submit(): void {
    this.http.post<any>('/api/v1/public/contact', {
      name: this.name, email: this.email, phone: this.phone, topic: this.topic, message: this.message
    }).subscribe({
      next: (res) => this.submittedRef.set(res.reference || 'QCINQ')
    });
  }
}
