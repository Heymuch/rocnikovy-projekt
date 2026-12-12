import { FormControl, FormGroup } from '@angular/forms';

import {
  departureNotBeforeOriginalValidator,
  getMinDepartureDay,
  minDepartureDateValidator,
  notBlank,
} from './order.validators';

/** „Dnes“ = 8. 12. 2026 14:00 → hranice 7 dní = 15. 12. 2026 00:00 */
const NOW = new Date(2026, 11, 8, 14, 0);
const day = (d: number, h = 0, m = 0) => new Date(2026, 11, d, h, m);

describe('pravidlo odjezdu při vytváření a úpravě objednávky', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(NOW);
  });
  afterEach(() => vi.useRealTimers());

  const dateErrors = (value: Date, original: Date | null) =>
    minDepartureDateValidator(() => original)(new FormControl(value));

  describe('nová objednávka', () => {
    it('odjezd musí být nejdřív za 7 dní', () => {
      expect(dateErrors(day(15), null)).toBeNull();
      expect(dateErrors(day(14), null)).toEqual({ minDepartureDate: { days: 7 } });
    });
  });

  describe('úprava – původní odjezd zítra (blíž než 7 dní)', () => {
    const original = day(9, 8, 0);

    it('původní den i pozdější termín jsou povolené', () => {
      expect(getMinDepartureDay(original)).toEqual(day(9));
      expect(dateErrors(day(9), original)).toBeNull();
      expect(dateErrors(day(12), original)).toBeNull();
      expect(dateErrors(day(20), original)).toBeNull();
    });

    it('dřívější den než původní je chyba s vlastní hláškou', () => {
      expect(dateErrors(day(8), original)).toEqual({ departureBeforeOriginal: true });
    });
  });

  describe('úprava – původní odjezd za 10 dní (dál než 7 dní)', () => {
    const original = day(18, 8, 0);

    it('platí běžné pravidlo 7 dní, posunout dřív až na hranici jde', () => {
      expect(getMinDepartureDay(original)).toEqual(day(15));
      expect(dateErrors(day(15), original)).toBeNull();
      expect(dateErrors(day(14), original)).toEqual({ minDepartureDate: { days: 7 } });
    });
  });

  describe('čas ve stejný den jako původní odjezd', () => {
    const groupErrors = (date: Date, time: Date, original: Date | null) =>
      departureNotBeforeOriginalValidator(() => original)(
        new FormGroup({
          preferredDeparture: new FormGroup({
            date: new FormControl(date),
            time: new FormControl(time),
          }),
        }),
      );

    it('dřívější čas než původní je chyba, stejný nebo pozdější ne', () => {
      const original = day(9, 8, 0);
      expect(groupErrors(day(9), day(9, 6, 0), original)).toEqual({
        departureBeforeOriginal: true,
      });
      expect(groupErrors(day(9), day(9, 8, 0), original)).toBeNull();
      expect(groupErrors(day(9), day(9, 10, 30), original)).toBeNull();
    });

    it('sekundy v původním odjezdu nevadí (formulář pracuje s minutami)', () => {
      const original = new Date(2026, 11, 9, 8, 0, 45);
      expect(groupErrors(day(9), day(9, 8, 0), original)).toBeNull();
    });

    it('netýká se nové objednávky ani vzdáleného původního odjezdu', () => {
      expect(groupErrors(day(9), day(9, 6, 0), null)).toBeNull();
      expect(groupErrors(day(18), day(18, 6, 0), day(18, 8, 0))).toBeNull();
    });
  });
});

describe('notBlank', () => {
  const errors = (value: string | null) => notBlank(new FormControl(value));

  it('text jen z mezer je chyba', () => {
    expect(errors('   ')).toEqual({ notBlank: true });
    expect(errors('\t \n')).toEqual({ notBlank: true });
  });

  it('běžný text a prázdné pole (to hlídá required) chybu nemají', () => {
    expect(errors('Dřevo do Brna')).toBeNull();
    expect(errors('  a  ')).toBeNull();
    expect(errors('')).toBeNull();
    expect(errors(null)).toBeNull();
  });
});
