import { AbstractControl, FormGroupDirective, NgForm, ValidationErrors, ValidatorFn } from '@angular/forms';
import { ErrorStateMatcher } from '@angular/material/core';
import { ORDER_VALIDATION } from './order.validation';

/**
 * Vrátí nejbližší povolené datum odjezdu (půlnoc za N dní od dneška).
 */
export function getMinDepartureDate(
  daysOffset: number = ORDER_VALIDATION.dates.minDaysBeforeDeparture,
): Date {
  const date = new Date();
  date.setHours(0, 0, 0, 0);
  date.setDate(date.getDate() + daysOffset);
  return date;
}

/** Původní odjezd zaokrouhlený dolů na minuty (formulář pracuje s minutami). */
function toMinutes(date: Date): Date {
  const result = new Date(date);
  result.setSeconds(0, 0);
  return result;
}

/**
 * Při úpravě objednávky: je původní odjezd blíž než N dní?
 * Pak smí zůstat zachovaný (nebo se posunout později), ale ne dřív.
 */
export function isOriginalDepartureBound(
  originalDeparture: Date | null,
): originalDeparture is Date {
  return (
    originalDeparture instanceof Date &&
    !Number.isNaN(originalDeparture.getTime()) &&
    originalDeparture.getTime() < getMinDepartureDate().getTime()
  );
}

/**
 * Nejbližší povolený den odjezdu (půlnoc):
 *  - nová objednávka: za N dní,
 *  - úprava s původním odjezdem blíž než N dní: den původního odjezdu.
 */
export function getMinDepartureDay(originalDeparture: Date | null = null): Date {
  if (!isOriginalDepartureBound(originalDeparture)) {
    return getMinDepartureDate();
  }

  const day = new Date(originalDeparture);
  day.setHours(0, 0, 0, 0);
  return day;
}

/**
 * Kontroluje den termínu: alespoň N dní dopředu, při úpravě objednávky
 * s blízkým odjezdem nejdřív v den původního odjezdu.
 *
 * @param getOriginalDeparture při úpravě vrací původní odjezd objednávky, jinak `null`.
 */
export function minDepartureDateValidator(
  getOriginalDeparture: () => Date | null = () => null,
): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const value = control.value;
    if (!(value instanceof Date) || Number.isNaN(value.getTime())) {
      return null;
    }

    const originalDeparture = getOriginalDeparture();
    const minDay = getMinDepartureDay(originalDeparture);

    if (value.getTime() >= minDay.getTime()) {
      return null;
    }

    return isOriginalDepartureBound(originalDeparture)
      ? { departureBeforeOriginal: true }
      : { minDepartureDate: { days: ORDER_VALIDATION.dates.minDaysBeforeDeparture } };
  };
}

/**
 * Křížový validátor pro úpravu objednávky s blízkým odjezdem: ve stejný den
 * jako původní odjezd nesmí být čas dřív než původní (ostatní dny hlídá
 * `minDepartureDateValidator` na poli data).
 */
export function departureNotBeforeOriginalValidator(
  getOriginalDeparture: () => Date | null,
): ValidatorFn {
  return (group: AbstractControl): ValidationErrors | null => {
    const originalDeparture = getOriginalDeparture();
    if (!isOriginalDepartureBound(originalDeparture)) {
      return null;
    }

    const departure = combineDateAndTime(
      group.get('preferredDeparture.date')?.value,
      group.get('preferredDeparture.time')?.value,
    );
    if (!departure || group.get('preferredDeparture.time')?.value == null) {
      return null;
    }

    const sameDay = departure.toDateString() === originalDeparture.toDateString();
    return sameDay && departure.getTime() < toMinutes(originalDeparture).getTime()
      ? { departureBeforeOriginal: true }
      : null;
  };
}

/**
 * Zobrazí chybový stav na poli času odjezdu i při křížové chybě
 * `departureBeforeOriginal` na hlavní FormGroup.
 */
export class DepartureTimeErrorStateMatcher implements ErrorStateMatcher {
  isErrorState(control: AbstractControl | null, form: FormGroupDirective | NgForm | null): boolean {
    const isInteracted = !!(control?.dirty || control?.touched || form?.submitted);
    const root = control?.parent?.parent;
    return isInteracted && !!(control?.invalid || root?.hasError('departureBeforeOriginal'));
  }
}

/**
 * Křížový validátor na úrovni FormGroup: příjezd musí být až po odjezdu
 * a mezi odjezdem a příjezdem musí být alespoň N dní.
 */
export const arrivalAfterDepartureValidator: ValidatorFn = (
  group: AbstractControl,
): ValidationErrors | null => {
  const depDate = group.get('preferredDeparture.date')?.value;
  const depTime = group.get('preferredDeparture.time')?.value;
  const arrDate = group.get('preferredArrival.date')?.value;
  const arrTime = group.get('preferredArrival.time')?.value;

  if (
    !(depDate instanceof Date) ||
    !(depTime instanceof Date) ||
    !(arrDate instanceof Date) ||
    !(arrTime instanceof Date)
  ) {
    return null;
  }

  const departure = combineDateAndTime(depDate, depTime);
  const arrival = combineDateAndTime(arrDate, arrTime);

  if (!departure || !arrival) {
    return null;
  }

  if (arrival.getTime() <= departure.getTime()) {
    return { arrivalBeforeDeparture: true };
  }

  const days = ORDER_VALIDATION.dates.minTimeWindowDays;
  const minArrival = new Date(departure);
  minArrival.setDate(minArrival.getDate() + days);

  return arrival.getTime() < minArrival.getTime() ? { minTimeWindow: { days } } : null;
};

/**
 * Zobrazí chybový stav na polích příjezdu i v případě křížové chyby na hlavní FormGroup.
 */
export class ArrivalErrorStateMatcher implements ErrorStateMatcher {
  isErrorState(control: AbstractControl | null, form: FormGroupDirective | NgForm | null): boolean {
    const isSubmitted = !!form?.submitted;
    const isInteracted = control?.dirty || control?.touched || isSubmitted;
    const hasControlError = !!(control?.invalid && isInteracted);
    const root = control?.parent?.parent;
    const hasGroupError = !!(
      (root?.hasError('arrivalBeforeDeparture') || root?.hasError('minTimeWindow')) &&
      isInteracted
    );
    return hasControlError || hasGroupError;
  }
}

export const differentStationsValidator: ValidatorFn = (
  group: AbstractControl,
): ValidationErrors | null => {
  const from = group.get('stationFrom')?.value;
  const to = group.get('stationTo')?.value;

  if (!from || !to) {
    return null;
  }

  return from === to ? { sameStations: true } : null;
};

/** Neprázdný text nesmí obsahovat jen mezery (prázdné pole hlídá `Validators.required`). */
export const notBlank: ValidatorFn = (control) =>
  typeof control.value === 'string' && control.value.length > 0 && control.value.trim() === ''
    ? { notBlank: true }
    : null;

export function combineDateAndTime(
  date: Date | null | undefined,
  time: Date | null | undefined,
): Date | null {
  if (!(date instanceof Date) || Number.isNaN(date.getTime())) {
    return null;
  }

  const result = new Date(date);
  if (time instanceof Date && !Number.isNaN(time.getTime())) {
    result.setHours(time.getHours(), time.getMinutes(), 0, 0);
  } else {
    result.setHours(0, 0, 0, 0);
  }

  return result;
}

export function stepValidator(step: number): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const value = control.value;

    if (value === null || value === '' || typeof value !== 'number') {
      return null;
    }

    const multiple = value / step;
    return Math.abs(multiple - Math.round(multiple)) < 1e-9 ? null : { step: true };
  };
}
