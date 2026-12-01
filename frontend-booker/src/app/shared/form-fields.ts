import { Provider } from '@angular/core';
import { MAT_FORM_FIELD_DEFAULT_OPTIONS, MatFormFieldDefaultOptions } from '@angular/material/form-field';

/**
 * Invoervelden: omlijnd en het label áltijd in de rand (ook leeg), zoals in de dialogen van de medewerkersapp.
 * Zet in het scherm of de dialoog: `providers: [FORM_FIELDS]`. Bewust niet in app.config: dan komt het
 * formulierveld-pakket in de start-bundel, terwijl alleen lazy schermen velden hebben.
 */
export const FORM_FIELDS: Provider = {
  provide: MAT_FORM_FIELD_DEFAULT_OPTIONS,
  useValue: { appearance: 'outline', floatLabel: 'always' } satisfies MatFormFieldDefaultOptions,
};
