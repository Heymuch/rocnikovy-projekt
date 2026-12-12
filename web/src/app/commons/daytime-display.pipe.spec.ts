import { computed, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { registerLocaleData } from '@angular/common';
import localeCs from '@angular/common/locales/cs';
import localeEnGb from '@angular/common/locales/en-GB';

import { DaytimeDisplayPipe } from './daytime-display.pipe';
import { LanguageService } from 'src/app/commons/i18n/language.service';

registerLocaleData(localeCs, 'cs-CZ');
registerLocaleData(localeEnGb, 'en-GB');

describe('DaytimeDisplayPipe', () => {
  const language = signal<'cs' | 'en'>('cs');
  let pipe: DaytimeDisplayPipe;

  beforeEach(() => {
    language.set('cs');

    TestBed.configureTestingModule({
      providers: [
        DaytimeDisplayPipe,
        {
          provide: LanguageService,
          useValue: {
            locale: computed(() => (language() === 'cs' ? 'cs-CZ' : 'en-GB')),
            dateTimeFormat: computed(() =>
              language() === 'cs' ? 'd. M. y H:mm' : 'd MMM y, HH:mm',
            ),
          },
        },
      ],
    });

    pipe = TestBed.inject(DaytimeDisplayPipe);
  });

  // Lokální čas, aby výsledek nezávisel na časovém pásmu počítače.
  const date = new Date(2026, 11, 1, 14, 5);

  it('česky zobrazí datum ve tvaru „1. 12. 2026 14:05“', () => {
    expect(pipe.transform(date)).toBe('1. 12. 2026 14:05');
  });

  it('po přepnutí jazyka zobrazí anglický formát', () => {
    expect(pipe.transform(date)).toBe('1. 12. 2026 14:05');

    language.set('en');

    expect(pipe.transform(date)).toBe('1 Dec 2026, 14:05');
  });

  it('prázdná hodnota dá null', () => {
    expect(pipe.transform(null)).toBeNull();
    expect(pipe.transform(undefined)).toBeNull();
    expect(pipe.transform('')).toBeNull();
  });
});
