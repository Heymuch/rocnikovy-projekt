import { TestBed } from '@angular/core/testing';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';

import { PaginatorIntl } from './paginator-intl';

describe('PaginatorIntl', () => {
  let intl: PaginatorIntl;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideTranslateService(), PaginatorIntl],
    });

    TestBed.inject(TranslateService).setTranslation('cs', {
      common: { pagination: { of: 'z', itemsPerPage: 'Položek na stránku' } },
    });
    TestBed.inject(TranslateService).use('cs');

    intl = TestBed.inject(PaginatorIntl);
  });

  it('popisky stránkování se přeloží', () => {
    expect(intl.itemsPerPageLabel).toBe('Položek na stránku');
  });

  it('rozsah položek počítá od jedničky', () => {
    expect(intl.getRangeLabel(0, 10, 35)).toBe('1 – 10 z 35');
    expect(intl.getRangeLabel(1, 10, 35)).toBe('11 – 20 z 35');
  });

  it('poslední stránka končí počtem položek, ne velikostí stránky', () => {
    expect(intl.getRangeLabel(3, 10, 35)).toBe('31 – 35 z 35');
  });

  it('prázdný seznam zobrazí „0 z 0“', () => {
    expect(intl.getRangeLabel(0, 10, 0)).toBe('0 z 0');
  });
});
