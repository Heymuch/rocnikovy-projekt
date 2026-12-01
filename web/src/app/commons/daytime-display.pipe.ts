import { Pipe, PipeTransform, inject } from '@angular/core';
import { formatDate } from '@angular/common';
import { LanguageService } from 'src/app/commons/i18n/language.service';

/**
 * Formátuje datum a čas podle aktuálního jazyka (cs: 1. 12. 2026 14:48, en: 1 Dec 2026, 14:48).
 * Pipe je impure, aby reagovala na přepnutí jazyka; výsledek se cachuje.
 */
@Pipe({
  name: 'daytimeDisplay',
  pure: false,
})
export class DaytimeDisplayPipe implements PipeTransform {
  readonly #language = inject(LanguageService);

  #lastValue: Date | string | null | undefined;
  #lastLocale = '';
  #lastResult: string | null = null;

  transform(value: Date | string | null | undefined): string | null {
    const locale = this.#language.locale();
    const format = this.#language.dateTimeFormat();

    if (value === this.#lastValue && locale === this.#lastLocale) {
      return this.#lastResult;
    }

    this.#lastValue = value;
    this.#lastLocale = locale;
    this.#lastResult = value == null || value === '' ? null : formatDate(value, format, locale);

    return this.#lastResult;
  }
}
