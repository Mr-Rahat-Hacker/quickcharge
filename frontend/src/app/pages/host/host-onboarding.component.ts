import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { HeaderComponent } from '../../shared/header.component';
import { AuthService } from '../../core/auth.service';

@Component({
  selector: 'qc-host-onboarding',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, HeaderComponent],
  template: `
    <qc-header />
    <div class="bg-[#F5F7F9] min-h-screen py-10">
      <div class="qc-container max-w-4xl">
        <div class="mb-6">
          <p class="text-xs font-semibold uppercase tracking-wider text-[#006B4F]">Host Registration</p>
          <h1 class="text-2xl sm:text-3xl font-bold text-[#102A43]">9-Step Charging Host Onboarding</h1>
          <p class="text-sm text-[#475467]">Register existing charging equipment or request QuickCharge installation at your property.</p>
        </div>

        @if (submittedApp(); as app) {
          <div class="qc-card p-8 text-center space-y-4">
            <div class="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-[#ECFDF3] text-[#006B4F] text-xl font-bold">&#10003;</div>
            <h2 class="text-2xl font-bold text-[#102A43]">Application Submitted!</h2>
            <p class="text-sm text-[#475467]">Reference Number: <strong class="font-mono text-[#102A43]">{{ app.applicationNumber }}</strong></p>
            <p class="text-xs text-[#667085] max-w-md mx-auto">Your application is now in status <strong>{{ app.status }}</strong>. Upload optional sample documents below or track status in the Host Portal.</p>
            <div class="flex justify-center gap-3 pt-2">
              <a routerLink="/host/dashboard" class="qc-btn-primary">Go to Host Portal</a>
              <a routerLink="/driver/dashboard" class="qc-btn-secondary">Back to Driver Dashboard</a>
            </div>
          </div>
        } @else {
          <!-- Step Indicator -->
          <div class="flex items-center gap-1.5 overflow-x-auto pb-4 mb-6">
            @for (label of stepLabels; track label; let i = $index) {
              <button type="button" (click)="step.set(i + 1)"
                      [class]="step() === i + 1 ? 'bg-[#006B4F] text-white' : step() > i + 1 ? 'bg-[#E8F4F0] text-[#006B4F]' : 'bg-white text-[#667085] border border-[#E4E7EC]'"
                      class="shrink-0 rounded-full px-3 py-1 text-xs font-semibold transition">
                {{ i + 1 }}. {{ label }}
              </button>
            }
          </div>

          <div class="qc-card p-6 sm:p-8 space-y-6">
            @switch (step()) {
              @case (1) {
                <h2 class="text-lg font-bold text-[#102A43]">Step 1: Account &amp; Scenario</h2>
                <div class="grid sm:grid-cols-2 gap-4">
                  <div class="sm:col-span-2">
                    <label class="qc-label">Onboarding Scenario</label>
                    <select class="qc-input" [(ngModel)]="data.onboardingType">
                      <option value="EXISTING_EQUIPMENT">A. I already own approved EV charging equipment</option>
                      <option value="REQUEST_INSTALLATION">B. I want QuickCharge to arrange equipment installation</option>
                    </select>
                  </div>
                  <div><label class="qc-label">Applicant Name</label><input class="qc-input" [(ngModel)]="data.applicantName" /></div>
                  <div><label class="qc-label">Mobile Number</label><input class="qc-input" [(ngModel)]="data.mobileNumber" /></div>
                  <div><label class="qc-label">Email</label><input class="qc-input" [(ngModel)]="data.email" /></div>
                  <div>
                    <label class="qc-label">Host Type</label>
                    <select class="qc-input" [(ngModel)]="data.hostType">
                      <option value="INDIVIDUAL">Individual Homeowner</option>
                      <option value="BUSINESS">Business / Society / Organization</option>
                    </select>
                  </div>
                  <div><label class="qc-label">Business / Property Display Name</label><input class="qc-input" [(ngModel)]="data.businessName" placeholder="e.g. Baner Green Driveway EV" /></div>
                  <div>
                    <label class="qc-label">Category</label>
                    <select class="qc-input" [(ngModel)]="data.businessCategory">
                      <option value="INDIVIDUAL">Individual Homeowner</option>
                      <option value="HIGHWAY_DHABA">Highway Dhaba</option>
                      <option value="HIGHWAY_RESTAURANT">Highway Restaurant</option>
                      <option value="KIRANA_STORE">Kirana Store</option>
                      <option value="TEA_STALL">Tea Stall</option>
                      <option value="FARMER">Farmer</option>
                      <option value="HOTEL">Hotel</option>
                      <option value="RESIDENTIAL_SOCIETY">Residential Society</option>
                      <option value="COMMERCIAL_BUILDING">Commercial Building</option>
                      <option value="OFFICE">Office</option>
                    </select>
                  </div>
                </div>
              }
              @case (2) {
                <h2 class="text-lg font-bold text-[#102A43]">Step 2: Property Details</h2>
                <div class="grid sm:grid-cols-2 gap-4">
                  <div><label class="qc-label">Property Type</label><select class="qc-input" [(ngModel)]="data.propertyDetails.propertyType"><option>RESIDENTIAL</option><option>COMMERCIAL</option><option>HIGHWAY</option><option>RURAL</option></select></div>
                  <div><label class="qc-label">Ownership Status</label><select class="qc-input" [(ngModel)]="data.propertyDetails.ownershipStatus"><option>OWNED</option><option>LEASED</option><option>SOCIETY_AUTHORIZED</option></select></div>
                  <div><label class="qc-label">Available Parking Spaces</label><input type="number" class="qc-input" [(ngModel)]="data.propertyDetails.parkingSpaces" /></div>
                  <div><label class="qc-label">Access Type</label><select class="qc-input" [(ngModel)]="data.propertyDetails.accessType"><option value="PUBLIC">Public</option><option value="RESTRICTED">Restricted / Society</option></select></div>
                </div>
              }
              @case (3) {
                <h2 class="text-lg font-bold text-[#102A43]">Step 3: Location (Pune / Maharashtra)</h2>
                <div class="grid sm:grid-cols-2 gap-4">
                  <div class="sm:col-span-2"><label class="qc-label">Street Address</label><input class="qc-input" [(ngModel)]="data.locationDetails.address" placeholder="Plot / Survey No, Road Name" /></div>
                  <div><label class="qc-label">Area / Locality</label><input class="qc-input" [(ngModel)]="data.locationDetails.area" placeholder="Wakad, Chakan, Lonavala..." /></div>
                  <div><label class="qc-label">City</label><input class="qc-input" [(ngModel)]="data.locationDetails.city" /></div>
                  <div><label class="qc-label">Taluka / District</label><input class="qc-input" [(ngModel)]="data.locationDetails.district" /></div>
                  <div><label class="qc-label">PIN Code</label><input class="qc-input" [(ngModel)]="data.locationDetails.pinCode" /></div>
                  <div><label class="qc-label">Latitude</label><input type="number" step="0.0001" class="qc-input" [(ngModel)]="data.locationDetails.latitude" /></div>
                  <div><label class="qc-label">Longitude</label><input type="number" step="0.0001" class="qc-input" [(ngModel)]="data.locationDetails.longitude" /></div>
                </div>
              }
              @case (4) {
                <h2 class="text-lg font-bold text-[#102A43]">Step 4: Electricity Infrastructure</h2>
                <div class="grid sm:grid-cols-2 gap-4">
                  <div><label class="qc-label">Electricity Provider</label><input class="qc-input" [(ngModel)]="data.electricityDetails.provider" placeholder="MSEDCL" /></div>
                  <div><label class="qc-label">Connection Category</label><select class="qc-input" [(ngModel)]="data.electricityDetails.category"><option>LT Residential</option><option>LT Commercial</option><option>HT Industrial</option><option>EV Tariff</option></select></div>
                  <div><label class="qc-label">Sanctioned Load (kW)</label><input type="number" class="qc-input" [(ngModel)]="data.electricityDetails.sanctionedLoadKw" /></div>
                  <div><label class="qc-label">Available Capacity (kW)</label><input type="number" class="qc-input" [(ngModel)]="data.electricityDetails.availableCapacityKw" /></div>
                  <label class="flex items-center gap-2 text-sm"><input type="checkbox" [(ngModel)]="data.electricityDetails.hasSolar" class="accent-[#006B4F]" /> Solar Rooftop Available</label>
                </div>
              }
              @case (5) {
                <h2 class="text-lg font-bold text-[#102A43]">Step 5: Charging Equipment</h2>
                <div class="grid sm:grid-cols-2 gap-4">
                  <div><label class="qc-label">Manufacturer</label><input class="qc-input" [(ngModel)]="data.equipmentDetails.manufacturer" /></div>
                  <div><label class="qc-label">Model</label><input class="qc-input" [(ngModel)]="data.equipmentDetails.model" /></div>
                  <div><label class="qc-label">Serial Number</label><input class="qc-input" [(ngModel)]="data.equipmentDetails.serialNumber" /></div>
                  <div><label class="qc-label">Connector Type</label><select class="qc-input" [(ngModel)]="data.equipmentDetails.connectorType"><option>TYPE_2_AC</option><option>CCS2_DC</option><option>BHARAT_AC001</option><option>ATHER_LECCS</option></select></div>
                  <div><label class="qc-label">Rated Power (kW)</label><input type="number" class="qc-input" [(ngModel)]="data.equipmentDetails.ratedPowerKw" /></div>
                  <div><label class="qc-label">Ports</label><input type="number" class="qc-input" [(ngModel)]="data.equipmentDetails.ports" /></div>
                </div>
              }
              @case (6) {
                <h2 class="text-lg font-bold text-[#102A43]">Step 6: Verification Documents (MinIO Private Storage)</h2>
                <p class="text-xs text-[#475467]">Reference documents can be attached now or uploaded after application number generation in dev mode.</p>
                <div class="grid sm:grid-cols-2 gap-3 text-xs">
                  <div class="rounded-lg border border-dashed border-[#D0D5DD] p-4"><strong>Identity Proof Reference</strong><br><input class="qc-input mt-2" [(ngModel)]="data.electricityDetails.idRef" placeholder="Fictional Dev Ref (e.g. ID-DEV-01)" /></div>
                  <div class="rounded-lg border border-dashed border-[#D0D5DD] p-4"><strong>Electricity Bill Reference</strong><br><input class="qc-input mt-2" [(ngModel)]="data.electricityDetails.billRef" placeholder="MSEDCL Consumer # (Dev)" /></div>
                </div>
              }
              @case (7) {
                <h2 class="text-lg font-bold text-[#102A43]">Step 7: Business &amp; Pricing Configuration</h2>
                <div class="grid sm:grid-cols-2 gap-4">
                  <div><label class="qc-label">Proposed Tariff (INR / kWh)</label><input type="number" step="0.5" class="qc-input" [(ngModel)]="data.businessConfig.proposedTariffInr" /></div>
                  <div><label class="qc-label">Parking Fee (INR)</label><input type="number" class="qc-input" [(ngModel)]="data.businessConfig.parkingFeeInr" /></div>
                  <label class="flex items-center gap-2 text-sm"><input type="checkbox" [(ngModel)]="data.businessConfig.open24x7" class="accent-[#006B4F]" /> Open 24x7</label>
                </div>
              }
              @case (8) {
                <h2 class="text-lg font-bold text-[#102A43]">Step 8: Settlement Configuration</h2>
                <div class="grid sm:grid-cols-2 gap-4">
                  <div><label class="qc-label">Account Holder Name</label><input class="qc-input" [(ngModel)]="data.settlementConfig.accountHolder" /></div>
                  <div><label class="qc-label">Masked Bank Account</label><input class="qc-input" [(ngModel)]="data.settlementConfig.maskedAccount" placeholder="XXXX-XXXX-1234" /></div>
                  <div><label class="qc-label">UPI Reference</label><input class="qc-input" [(ngModel)]="data.settlementConfig.upi" placeholder="name&#64;upi" /></div>
                  <div><label class="qc-label">Payout Cycle</label><select class="qc-input" [(ngModel)]="data.settlementConfig.cycle"><option>WEEKLY</option><option>BIWEEKLY</option><option>MONTHLY</option></select></div>
                </div>
              }
              @case (9) {
                <h2 class="text-lg font-bold text-[#102A43]">Step 9: Review &amp; Submit</h2>
                <div class="rounded-lg bg-[#F5F7F9] border border-[#E4E7EC] p-4 text-xs space-y-1.5">
                  <div><strong>Applicant:</strong> {{ data.applicantName }} ({{ data.email }})</div>
                  <div><strong>Business/Space:</strong> {{ data.businessName }} · {{ data.businessCategory }}</div>
                  <div><strong>Location:</strong> {{ data.locationDetails.address }}, {{ data.locationDetails.area }}, {{ data.locationDetails.city }}</div>
                  <div><strong>Infrastructure:</strong> {{ data.electricityDetails.provider }} · {{ data.electricityDetails.sanctionedLoadKw }} kW</div>
                  <div><strong>Proposed Tariff:</strong> &#8377;{{ data.businessConfig.proposedTariffInr }}/kWh</div>
                </div>
                <label class="flex items-start gap-2 text-xs text-[#344054]">
                  <input type="checkbox" [(ngModel)]="data.declarationAccepted" class="mt-0.5 accent-[#006B4F]" />
                  I confirm this information is accurate and understand station activation requires field verification and qualified electrical safety approval.
                </label>
              }
            }

            <div class="flex justify-between pt-4 border-t border-[#E4E7EC]">
              <button type="button" (click)="step.set(step() - 1)" [disabled]="step() === 1" class="qc-btn-secondary">Back</button>
              @if (step() < 9) {
                <button type="button" (click)="step.set(step() + 1)" class="qc-btn-primary">Next Step &rarr;</button>
              } @else {
                <button type="button" (click)="submit()" [disabled]="!data.declarationAccepted || busy()" class="qc-btn-primary">
                  {{ busy() ? 'Submitting...' : 'Submit Host Application' }}
                </button>
              }
            </div>
          </div>
        }
      </div>
    </div>
  `
})
export class HostOnboardingComponent {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);

  readonly step = signal(1);
  readonly busy = signal(false);
  readonly submittedApp = signal<any>(null);
  readonly stepLabels = ['Account', 'Property', 'Location', 'Power', 'Equipment', 'Docs', 'Pricing', 'Payout', 'Review'];

  data: any = {
    onboardingType: 'EXISTING_EQUIPMENT',
    applicantName: this.auth.user()?.fullName || '',
    mobileNumber: this.auth.user()?.mobileNumber || '+919820012345',
    email: this.auth.user()?.email || '',
    hostType: 'INDIVIDUAL',
    businessName: '',
    businessCategory: 'INDIVIDUAL',
    propertyDetails: { propertyType: 'RESIDENTIAL', ownershipStatus: 'OWNED', parkingSpaces: 2, accessType: 'PUBLIC' },
    locationDetails: { address: '', area: 'Baner', city: 'Pune', district: 'Pune', state: 'Maharashtra', pinCode: '411045', latitude: 18.559, longitude: 73.7868 },
    electricityDetails: { provider: 'MSEDCL', category: 'LT Commercial', sanctionedLoadKw: 15, availableCapacityKw: 10, hasSolar: false },
    equipmentDetails: { manufacturer: 'QuickCharge Systems', model: 'QC-AC22 Smart', serialNumber: 'SN-DEV-NEW-01', connectorType: 'TYPE_2_AC', ratedPowerKw: 22, ports: 2 },
    businessConfig: { proposedTariffInr: 14.5, parkingFeeInr: 0, open24x7: true },
    settlementConfig: { accountHolder: this.auth.user()?.fullName || '', maskedAccount: 'XXXX-XXXX-4521', upi: 'host@upi', cycle: 'WEEKLY' },
    declarationAccepted: false
  };

  submit(): void {
    this.busy.set(true);
    this.http.post<any>('/api/v1/hosts/applications', this.data).subscribe({
      next: (res) => { this.submittedApp.set(res); this.busy.set(false); },
      error: () => this.busy.set(false)
    });
  }
}
