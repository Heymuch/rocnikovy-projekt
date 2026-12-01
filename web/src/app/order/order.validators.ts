import {
  AbstractControl,
  FormGroupDirective,
  NgForm,
  ValidationErrors,
  ValidatorFn,
} from '@angular/forms';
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

/**
 * Kontroluje, že zadaný termín je alespoň N dní v budoucnosti.
 */
export function minDepartureDateValidator(
  daysOffset: number = ORDER_VALIDATION.dates.minDaysBeforeDeparture,
): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const value = control.value;
    if (!(value instanceof Date) || Number.isNaN(value.getTime())) {
      return null;
    }

    const minDate = getMinDepartureDate(daysOffset);
    return value.getTime() < minDate.getTime()
      ? { minDepartureDate: { days: daysOffset } }
      : null;
  };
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
    const isInteracted = (control?.dirty || control?.touched || isSubmitted);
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
