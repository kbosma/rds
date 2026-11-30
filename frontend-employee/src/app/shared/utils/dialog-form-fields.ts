import { Provider } from '@angular/core';
import { MAT_FORM_FIELD_DEFAULT_OPTIONS, MatFormFieldDefaultOptions } from '@angular/material/form-field';

/**
 * Standaard voor invoervelden in een dialoog: omlijnd, en het label staat áltijd in de rand (ook als het veld leeg
 * is). Zo ziet de gebruiker bij elk veld meteen wat erin hoort, en staan lege en gevulde velden er hetzelfde bij.
 * Zet in de dialoog: `providers: [DIALOG_FORM_FIELDS]`. Geldt ook voor componenten binnen de dialoog
 * (bv. de adres-editor). Lijst- en filterschermen houden de Material-standaard.
 */
export const DIALOG_FORM_FIELDS: Provider = {
  provide: MAT_FORM_FIELD_DEFAULT_OPTIONS,
  useValue: { appearance: 'outline', floatLabel: 'always' } satisfies MatFormFieldDefaultOptions,
};
