import { Injectable, inject, signal } from '@angular/core';
import { AuthService } from '../../core/auth/auth.service';
import { OrganizationSettingsService } from './organization-settings.service';

/**
 * Betaalt de organisatie via RDS (§13.2 voorstel leveranciersbetalingen)? Bepaalt of het menu de betaalruns toont.
 * Standaard aan, zoals in de database; wie de instellingen niet mag lezen houdt die standaard (de API beslist toch).
 */
@Injectable({ providedIn: 'root' })
export class PayViaRdsService {
  private auth = inject(AuthService);
  private settings = inject(OrganizationSettingsService);

  readonly enabled = signal(true);

  load() {
    if (!this.auth.hasAuthority('SUPPLIER_PAYMENT_READ') || !this.auth.hasAuthority('ORGANIZATION_SETTINGS_READ')) return;
    this.settings.getMine().subscribe({
      next: (s) => this.enabled.set(s.payViaRds !== false),
      error: () => this.enabled.set(true),
    });
  }

  set(value: boolean) {
    this.enabled.set(value);
  }
}
