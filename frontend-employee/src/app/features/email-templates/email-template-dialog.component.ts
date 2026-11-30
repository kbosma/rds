import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatDialogModule, MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { EmailTemplateService } from './email-template.service';
import { TemplateBodyEditorComponent } from '../../shared/template-editor/template-body-editor.component';
import { BOOKING_REPEAT_TABLES, EMAIL_VARIABLE_GROUPS } from '../../shared/template-editor/template-variables';
import { EmailTemplate } from '../../shared/models';
import { DIALOG_FORM_FIELDS } from '../../shared/utils/dialog-form-fields';

export interface EmailTemplateDialogData {
  template?: EmailTemplate;
  /** Alleen inzien: velden uitgeschakeld en geen opslaan-knop. */
  readOnly?: boolean;
}

@Component({
  selector: 'app-email-template-dialog',
  standalone: true,
  providers: [DIALOG_FORM_FIELDS],
  imports: [
    FormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatIconModule,
    MatProgressSpinnerModule,
    MatSnackBarModule,
    TranslatePipe,
    TemplateBodyEditorComponent,
  ],
  template: `
    <h2 mat-dialog-title>{{ (readOnly ? 'emailTemplates.viewTitle' : isEdit ? 'emailTemplates.editTitle' : 'emailTemplates.newTitle') | translate }}</h2>
    <mat-dialog-content [class.readonly-view]="readOnly">
      <!-- Naam en omschrijving horen bij elkaar (hoe vind je de template terug); onderwerp en inhoud vormen de e-mail. -->
      <div class="row">
        <mat-form-field class="flex-1">
          <mat-label>{{ 'emailTemplates.name' | translate }}</mat-label>
          <input matInput [(ngModel)]="name" [disabled]="readOnly" required />
        </mat-form-field>
        <mat-form-field class="flex-2">
          <mat-label>{{ 'common.description' | translate }}</mat-label>
          <input matInput [(ngModel)]="description" [disabled]="readOnly" />
        </mat-form-field>
      </div>

      <mat-form-field appearance="outline" class="full-width">
        <mat-label>{{ 'emailTemplates.subject' | translate }}</mat-label>
        <input matInput [(ngModel)]="subject" [disabled]="readOnly" required />
      </mat-form-field>

      <label class="editor-label">{{ 'emailTemplates.bodyHtml' | translate }}</label>
      <app-template-body-editor [(ngModel)]="bodyHtml" [disabled]="readOnly" [variableGroups]="variableGroups"
                                [repeatTables]="repeatTables"></app-template-body-editor>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ (readOnly ? 'common.close' : 'common.cancel') | translate }}</button>
      @if (!readOnly) {
        <button mat-raised-button color="primary" (click)="save()" [disabled]="!canSave() || saving()">
          @if (saving()) {
            <mat-spinner diameter="20"></mat-spinner>
          } @else {
            <ng-container><mat-icon>save</mat-icon> {{ 'common.save' | translate }}</ng-container>
          }
        </button>
      }
    </mat-dialog-actions>
  `,
  styles: [`
    .editor-label { display: block; font-size: 12px; color: var(--ui-text-muted); margin: 4px 0 6px; }
  `],
})
export class EmailTemplateDialogComponent {
  readonly variableGroups = EMAIL_VARIABLE_GROUPS;
  readonly repeatTables = BOOKING_REPEAT_TABLES;

  private dialogRef = inject(MatDialogRef<EmailTemplateDialogComponent>);
  private data: EmailTemplateDialogData = inject(MAT_DIALOG_DATA);
  private emailTemplateService = inject(EmailTemplateService);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);

  isEdit: boolean;
  readOnly: boolean;
  name: string;
  description: string;
  subject: string;
  bodyHtml: string;

  saving = signal(false);

  constructor() {
    this.isEdit = !!this.data.template;
    this.readOnly = !!this.data.readOnly;
    this.name = this.data.template?.name ?? '';
    this.description = this.data.template?.description ?? '';
    this.subject = this.data.template?.subject ?? '';
    this.bodyHtml = this.data.template?.bodyHtml ?? '';
  }

  canSave(): boolean {
    return !!this.name.trim() && !!this.subject.trim() && !!this.bodyHtml.trim();
  }

  save() {
    if (this.readOnly || !this.canSave() || this.saving()) return;

    this.saving.set(true);
    const payload: Partial<EmailTemplate> = {
      name: this.name.trim(),
      description: this.description.trim(),
      subject: this.subject.trim(),
      bodyHtml: this.bodyHtml,
    };

    const request$ = this.isEdit
      ? this.emailTemplateService.update(this.data.template!.emailTemplateId, payload)
      : this.emailTemplateService.create(payload);

    request$.subscribe({
      next: () => {
        this.saving.set(false);
        this.snackBar.open(this.translate.instant('emailTemplates.saved'), this.translate.instant('common.close'), { duration: 3000 });
        this.dialogRef.close(true);
      },
      error: () => {
        this.saving.set(false);
        this.snackBar.open(this.translate.instant('emailTemplates.saveError'), this.translate.instant('common.close'), { duration: 5000 });
      },
    });
  }
}
