import { Pipe, PipeTransform } from '@angular/core';
import { ValidationErrors } from '@angular/forms';

export type ValidationErrorResult = {
  key: string;
  params?: Record<string, unknown>;
};

/**
 * Vestavěné chyby Angularu / Materialu mají jiný název nebo parametry než náš překlad.
 * Vlastní validátory nic mapovat nemusí: chyba `sameStations` → klíč `validation.sameStations`,
 * pokud je hodnota chyby objekt, předá se jako parametry překladu.
 */
const BUILT_IN_ERRORS: Record<string, (error: any) => ValidationErrorResult> = {
  required: () => ({ key: 'validation.required' }),
  maxlength: (e) => ({ key: 'validation.maxLength', params: { max: e.requiredLength } }),
  minlength: (e) => ({ key: 'validation.minLength', params: { min: e.requiredLength } }),
  min: (e) => ({ key: 'validation.min', params: { min: e.min } }),
  max: (e) => ({ key: 'validation.max', params: { max: e.max } }),
  matDatepickerParse: () => ({ key: 'validation.invalidDate' }),
  matDatepickerMin: () => ({ key: 'validation.dateTooEarly' }),
  matTimepickerParse: () => ({ key: 'validation.invalidTime' }),
};

@Pipe({
  name: 'validationError',
})
export class ValidationErrorPipe implements PipeTransform {
  transform(errors: ValidationErrors | null | undefined): ValidationErrorResult | null {
    const [name, value] = Object.entries(errors ?? {})[0] ?? [];

    if (!name) {
      return null;
    }

    return (
      BUILT_IN_ERRORS[name]?.(value) ?? {
        key: `validation.${name}`,
        params: typeof value === 'object' ? value : undefined,
      }
    );
  }
}
