import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { CommonModule } from '@angular/common';
import { FormatService } from './core/format.service';

@Component({
  selector: 'qc-root',
  standalone: true,
  imports: [CommonModule, RouterOutlet],
  template: `
    @if (!fmt.isOnline()) {
      <div class="sticky top-0 z-50 flex items-center justify-center gap-2 bg-[#102A43] px-4 py-2 text-xs font-medium text-white">
        <span class="h-2 w-2 rounded-full bg-amber-400"></span>
        You are currently offline. Cached station information remains viewable. Last sync: {{ fmt.lastSyncAt() }} IST
      </div>
    }
    <router-outlet />
  `
})
export class AppComponent {
  readonly fmt = inject(FormatService);
}
