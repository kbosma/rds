import { Component, input, Provider } from '@angular/core';
import { MAT_FORM_FIELD_DEFAULT_OPTIONS, MatFormFieldDefaultOptions } from '@angular/material/form-field';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';

/**
 * Invoervelden op de inlogschermen: omlijnd en het label áltijd in de rand (ook leeg), zoals in de dialogen van de
 * medewerkersapp. Zet in het scherm: `providers: [LOGIN_FORM_FIELDS]`. Bewust niet in app.config: dan komt het
 * formulierveld-pakket in de start-bundel, terwijl alleen deze (lazy) schermen velden hebben.
 */
export const LOGIN_FORM_FIELDS: Provider = {
  provide: MAT_FORM_FIELD_DEFAULT_OPTIONS,
  useValue: { appearance: 'outline', floatLabel: 'always' } satisfies MatFormFieldDefaultOptions,
};

/**
 * Gedeelde opbouw van de inlogschermen (code aanvragen, code invoeren): achtergrond in de huisstijl, kaart met titel,
 * één instructieregel en optioneel een foutmelding. Het formulier zelf komt via content projection.
 */
@Component({
  selector: 'app-login-shell',
  standalone: true,
  imports: [MatCardModule, MatIconModule, TranslatePipe],
  template: `
    <div class="login-wrapper">
      <mat-card class="login-card">
        <div class="login-header">
          <h1 class="app-title">{{ 'app.title' | translate }}</h1>
          <p class="app-subtitle">{{ 'app.subtitle' | translate }}</p>
        </div>
        <mat-card-content>
          <p class="instruction">{{ instruction() }}</p>
          @if (error()) {
            <div class="error-banner" role="alert">
              <mat-icon>error_outline</mat-icon>
              <span>{{ error() }}</span>
            </div>
          }
          <ng-content />
        </mat-card-content>
      </mat-card>
    </div>
  `,
  styles: [`
    .login-wrapper {
      display: flex;
      justify-content: center;
      align-items: center;
      min-height: 100vh;
      padding: 16px;
      /* Zachte achtergrond in de huisstijl van de organisatie (niet een vaste kleur). */
      background: linear-gradient(135deg, var(--ui-primary-soft) 0%, var(--ui-canvas) 100%);
    }
    .login-card { width: 100%; max-width: 420px; padding: 32px; border-radius: 12px; }
    /* Telefoon: minder binnenruimte, anders breekt de knoptekst over twee regels. */
    @media (max-width: 480px) {
      .login-wrapper { padding: 12px; }
      .login-card { padding: 20px 16px; }
    }
    .login-header { text-align: center; margin-bottom: 16px; }
    .app-title { margin: 0; font-size: 36px; font-weight: 700; letter-spacing: 2px; color: var(--theme-primary); }
    .app-subtitle { margin: 4px 0 0; font-size: 14px; color: var(--ui-text-muted); }
    .instruction { margin: 0 0 20px; text-align: center; font-size: 14px; color: var(--ui-text-muted); }
    .error-banner {
      display: flex;
      align-items: center;
      gap: 8px;
      margin-bottom: 16px;
      padding: 12px 16px;
      border-radius: 8px;
      font-size: 14px;
      color: #c62828;
      background-color: #ffebee;
    }
    .error-banner mat-icon { width: 20px; height: 20px; font-size: 20px; }
  `],
})
export class LoginShellComponent {
  /** De ene zin die zegt wat de gebruiker hier moet doen. */
  readonly instruction = input.required<string>();
  /** Foutmelding boven het formulier; leeg = geen melding. */
  readonly error = input('');
}
