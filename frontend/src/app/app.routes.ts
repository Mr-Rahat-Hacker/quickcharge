import { Routes } from '@angular/router';
import { authGuard, roleGuard } from './core/auth.guard';

export const routes: Routes = [
  // Public Corporate Website
  { path: '', loadComponent: () => import('./pages/home/home.component').then(m => m.HomeComponent) },
  { path: 'find-charger', loadComponent: () => import('./pages/find-charger/find-charger.component').then(m => m.FindChargerComponent) },
  { path: 'stations/:id', loadComponent: () => import('./pages/station-detail/station-detail.component').then(m => m.StationDetailComponent) },
  { path: 'become-a-host', loadComponent: () => import('./pages/info/info-page.component').then(m => m.InfoPageComponent), data: { page: 'become-a-host' } },
  { path: 'charging-solutions', loadComponent: () => import('./pages/info/info-page.component').then(m => m.InfoPageComponent), data: { page: 'charging-solutions' } },
  { path: 'smart-charger', loadComponent: () => import('./pages/info/info-page.component').then(m => m.InfoPageComponent), data: { page: 'smart-charger' } },
  { path: 'business', loadComponent: () => import('./pages/info/info-page.component').then(m => m.InfoPageComponent), data: { page: 'business' } },
  { path: 'how-it-works', loadComponent: () => import('./pages/info/info-page.component').then(m => m.InfoPageComponent), data: { page: 'how-it-works' } },
  { path: 'about', loadComponent: () => import('./pages/info/info-page.component').then(m => m.InfoPageComponent), data: { page: 'about' } },
  { path: 'contact', loadComponent: () => import('./pages/info/contact.component').then(m => m.ContactComponent) },
  { path: 'support', loadComponent: () => import('./pages/info/contact.component').then(m => m.ContactComponent), data: { supportMode: true } },
  { path: 'faq', loadComponent: () => import('./pages/info/info-page.component').then(m => m.InfoPageComponent), data: { page: 'faq' } },

  // Authentication
  { path: 'login', loadComponent: () => import('./pages/auth/login.component').then(m => m.LoginComponent) },
  { path: 'register', loadComponent: () => import('./pages/auth/register.component').then(m => m.RegisterComponent) },

  // Driver Portal
  {
    path: 'driver',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/driver/driver-portal.component').then(m => m.DriverPortalComponent),
    children: [
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
      { path: 'dashboard', loadComponent: () => import('./pages/driver/driver-dashboard.component').then(m => m.DriverDashboardComponent) },
      { path: 'map', loadComponent: () => import('./pages/find-charger/find-charger.component').then(m => m.FindChargerComponent) },
      { path: 'vehicles', loadComponent: () => import('./pages/driver/driver-vehicles.component').then(m => m.DriverVehiclesComponent) },
      { path: 'bookings', loadComponent: () => import('./pages/driver/driver-bookings.component').then(m => m.DriverBookingsComponent) },
      { path: 'charging', loadComponent: () => import('./pages/driver/live-charging.component').then(m => m.LiveChargingComponent) },
      { path: 'charging/:id', loadComponent: () => import('./pages/driver/live-charging.component').then(m => m.LiveChargingComponent) },
      { path: 'history', loadComponent: () => import('./pages/driver/driver-history.component').then(m => m.DriverHistoryComponent) },
      { path: 'payments', loadComponent: () => import('./pages/driver/driver-payments.component').then(m => m.DriverPaymentsComponent) },
      { path: 'invoices', loadComponent: () => import('./pages/driver/driver-payments.component').then(m => m.DriverPaymentsComponent) },
      { path: 'favourites', loadComponent: () => import('./pages/driver/driver-favourites.component').then(m => m.DriverFavouritesComponent) },
      { path: 'notifications', loadComponent: () => import('./pages/driver/driver-notifications.component').then(m => m.DriverNotificationsComponent) },
      { path: 'support', loadComponent: () => import('./pages/driver/driver-support.component').then(m => m.DriverSupportComponent) },
      { path: 'profile', loadComponent: () => import('./pages/driver/driver-profile.component').then(m => m.DriverProfileComponent) }
    ]
  },

  // Host Onboarding & Business Dashboard
  {
    path: 'host/onboarding',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/host/host-onboarding.component').then(m => m.HostOnboardingComponent)
  },
  {
    path: 'host',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/host/host-portal.component').then(m => m.HostPortalComponent),
    children: [
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
      { path: 'dashboard', loadComponent: () => import('./pages/host/host-dashboard.component').then(m => m.HostDashboardComponent) },
      { path: 'stations', loadComponent: () => import('./pages/host/host-stations.component').then(m => m.HostStationsComponent) },
      { path: 'earnings', loadComponent: () => import('./pages/host/host-earnings.component').then(m => m.HostEarningsComponent) },
      { path: 'settlements', loadComponent: () => import('./pages/host/host-earnings.component').then(m => m.HostEarningsComponent) }
    ]
  },

  // Field Verification & Technician Portal
  {
    path: 'field/inspections',
    canActivate: [roleGuard(['FIELD_VERIFIER', 'TECHNICIAN', 'ADMIN', 'SUPER_ADMIN'])],
    loadComponent: () => import('./pages/field/field-portal.component').then(m => m.FieldPortalComponent)
  },

  // Administration ERP Portal
  {
    path: 'admin',
    canActivate: [roleGuard(['SUPER_ADMIN', 'ADMIN', 'FINANCE_EXECUTIVE', 'SUPPORT_EXECUTIVE'])],
    loadComponent: () => import('./pages/admin/admin-portal.component').then(m => m.AdminPortalComponent),
    children: [
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
      { path: 'dashboard', loadComponent: () => import('./pages/admin/admin-dashboard.component').then(m => m.AdminDashboardComponent) },
      { path: 'applications', loadComponent: () => import('./pages/admin/admin-applications.component').then(m => m.AdminApplicationsComponent) },
      { path: 'devices', loadComponent: () => import('./pages/admin/admin-devices.component').then(m => m.AdminDevicesComponent) },
      { path: 'transactions', loadComponent: () => import('./pages/admin/admin-finance.component').then(m => m.AdminFinanceComponent) },
      { path: 'settlements', loadComponent: () => import('./pages/admin/admin-finance.component').then(m => m.AdminFinanceComponent) },
      { path: 'users', loadComponent: () => import('./pages/admin/admin-users.component').then(m => m.AdminUsersComponent) },
      { path: 'audit', loadComponent: () => import('./pages/admin/admin-audit.component').then(m => m.AdminAuditComponent) }
    ]
  },

  { path: '**', redirectTo: '' }
];
