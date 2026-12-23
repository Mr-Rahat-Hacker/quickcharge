import { Injectable, signal } from '@angular/core';

@Injectable({ providedIn: 'root' })
export class FormatService {
  readonly isOnline = signal<boolean>(typeof navigator !== 'undefined' ? navigator.onLine : true);
  readonly lastSyncAt = signal<string>(new Date().toLocaleTimeString('en-IN', { timeZone: 'Asia/Kolkata' }));

  constructor() {
    if (typeof window !== 'undefined') {
      window.addEventListener('online', () => {
        this.isOnline.set(true);
        this.lastSyncAt.set(new Date().toLocaleTimeString('en-IN', { timeZone: 'Asia/Kolkata' }));
      });
      window.addEventListener('offline', () => this.isOnline.set(false));
    }
  }

  inr(paise: number | string | null | undefined): string {
    const val = Number(paise ?? 0) / 100;
    return new Intl.NumberFormat('en-IN', {
      style: 'currency',
      currency: 'INR',
      minimumFractionDigits: 2,
      maximumFractionDigits: 2
    }).format(val);
  }

  kwh(wh: number | string | null | undefined): string {
    const val = Number(wh ?? 0) / 1000;
    return `${val.toFixed(2)} kWh`;
  }

  kw(watts: number | string | null | undefined): string {
    const val = Number(watts ?? 0) / 1000;
    return `${val.toFixed(1)} kW`;
  }

  istDateTime(value: string | null | undefined): string {
    if (!value) return '—';
    return new Date(value).toLocaleString('en-IN', {
      timeZone: 'Asia/Kolkata',
      day: '2-digit',
      month: 'short',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit'
    });
  }

  statusBadgeClass(status: string | null | undefined): string {
    switch ((status ?? '').toUpperCase()) {
      case 'ACTIVE':
      case 'AVAILABLE':
      case 'ONLINE':
      case 'APPROVED':
      case 'COMPLETED':
      case 'PAID':
      case 'SUCCESS':
      case 'VERIFIED':
      case 'SETTLED':
      case 'RESOLVED':
        return 'qc-badge qc-badge-green';
      case 'OCCUPIED':
      case 'PENDING':
      case 'PENDING_APPROVAL':
      case 'PENDING_SETTLEMENT':
      case 'DOCUMENT_REVIEW':
      case 'FIELD_VERIFICATION_PENDING':
      case 'TECHNICAL_INSPECTION_PENDING':
      case 'INSTALLATION_PENDING':
      case 'SYNC_PENDING':
      case 'OPEN_REVIEW':
      case 'IN_PROGRESS':
        return 'qc-badge qc-badge-amber';
      case 'RESERVED':
      case 'CONFIRMED':
      case 'CHECKED_IN':
      case 'CHARGING':
      case 'SUBMITTED':
      case 'UNDER_REVIEW':
        return 'qc-badge qc-badge-blue';
      case 'FAULT':
      case 'FAULTED':
      case 'REJECTED':
      case 'SUSPENDED':
      case 'FAILED':
      case 'OPEN':
        return 'qc-badge qc-badge-red';
      default:
        return 'qc-badge qc-badge-grey';
    }
  }
}
