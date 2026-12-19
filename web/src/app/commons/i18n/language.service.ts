import { computed, DOCUMENT, inject, Injectable, signal } from '@angular/core';
import { DateAdapter } from '@angular/material/core';
import { TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';
import { Locale } from 'date-fns';
import { cs, enGB } from 'date-fns/locale';

export const SUPPORTED_LANGUAGES = ['cs', 'en'] as const;
export type Language = (typeof SUPPORTED_LANGUAGES)[number];

export const DEFAULT_LANGUAGE: Language = 'cs';

const LOCALES: Record<Language, string> = {
  cs: 'cs-CZ',
  en: 'en-GB',
};

const DATE_ADAPTER_LOCALES: Record<Language, Locale> = {
  cs,
  en: enGB,
};

const DATE_TIME_FORMATS: Record<Language, string> = {
  cs: 'd. M. y H:mm',
  en: 'd MMM y, HH:mm',
};

const STORAGE_KEY = 'feicargo.language';

@Injectable({ providedIn: 'root' })
export class LanguageService {
  readonly #translate = inject(TranslateService);
  readonly #document = inject(DOCUMENT);
  readonly #dateAdapter = inject<DateAdapter<Date, Locale>>(DateAdapter);

  readonly #current = signal<Language>(DEFAULT_LANGUAGE);

  readonly current = this.#current.asReadonly();
  readonly locale = computed(() => LOCALES[this.#current()]);
  readonly dateTimeFormat = computed(() => DATE_TIME_FORMATS[this.#current()]);
  readonly next = computed<Language>(() => (this.#current() === 'cs' ? 'en' : 'cs'));

  init(): Observable<unknown> {
    return this.use(this.#resolveInitial());
  }

  use(language: Language): Observable<unknown> {
    this.#current.set(language);
    this.#document.documentElement.lang = language;
    this.#dateAdapter.setLocale(DATE_ADAPTER_LOCALES[language]);

    try {
      localStorage.setItem(STORAGE_KEY, language);
    } catch {}

    return this.#translate.use(language);
  }

  toggle(): void {
    this.use(this.next()).subscribe();
  }

  #resolveInitial(): Language {
    let stored: string | null;

    try {
      stored = localStorage.getItem(STORAGE_KEY);
    } catch {
      stored = null;
    }

    const browser = this.#document.defaultView?.navigator.language.slice(0, 2);

    return [stored, browser].find(isSupported) ?? DEFAULT_LANGUAGE;
  }
}

function isSupported(value: string | null | undefined): value is Language {
  return SUPPORTED_LANGUAGES.includes(value as Language);
}
