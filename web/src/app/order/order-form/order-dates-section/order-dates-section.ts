import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { FormGroup, ValidationErrors } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';

import { DaytimeDisplayPipe } from 'src/app/commons/daytime-display.pipe';
import { ValidationErrorResult } from 'src/app/commons/error/validation-error.pipe';
import { DateTimeControls, DateTimeField } from 'src/app/commons/ui/date-time-field/date-time-field';
import { ORDER_VALIDATION } from 'src/app/order/order.validation';
import { ArrivalErrorStateMatcher, DepartureTimeErrorStateMatcher } from 'src/app/order/order.validators';

/** Karta formuláře objednávky: preferovaný odjezd a příjezd. */
@Component({
  selector: 'app-order-dates-section',
  imports: [
    MatCardModule,
    MatIconModule,
    TranslatePipe,
    DaytimeDisplayPipe,
    DateTimeField,
  ],
  templateUrl: './order-dates-section.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  // Karta se v mřížce formuláře chová jako přímý potomek.
  host: { style: 'display: contents' },
})
export class OrderDatesSection {
  protected readonly validation = ORDER_VALIDATION;
  protected readonly arrivalErrorMatcher = new ArrivalErrorStateMatcher();
  protected readonly departureTimeErrorMatcher = new DepartureTimeErrorStateMatcher();

  readonly departure = input.required<FormGroup<DateTimeControls>>();
  readonly arrival = input.required<FormGroup<DateTimeControls>>();

  /** Nejbližší vybratelný den odjezdu a příjezdu v kalendáři. */
  readonly minDate = input.required<Date>();
  readonly minArrivalDate = input.required<Date>();

  /** Při úpravě objednávky její původní odjezd. */
  readonly originalDeparture = input<Date | null>(null);
  readonly keepsOriginalDeparture = input(false);

  /** Chyby celého formuláře (příjezd před odjezdem, krátké časové okno, …). */
  readonly groupErrors = input<ValidationErrors | null>(null);

  /** Úprava objednávky: ve stejný den nesmí být čas dřív než původní. */
  protected readonly departureTimeError = computed<ValidationErrorResult | null>(() =>
    this.groupErrors()?.['departureBeforeOriginal']
      ? { key: 'validation.departureBeforeOriginal' }
      : null
  );

  protected readonly arrivalDateError = computed<ValidationErrorResult | null>(() => {
    const errors = this.groupErrors();

    if (errors?.['arrivalBeforeDeparture']) {
      return { key: 'validation.arrivalBeforeDeparture' };
    }

    if (errors?.['minTimeWindow']) {
      return { key: 'validation.minTimeWindow', params: errors['minTimeWindow'] };
    }

    return null;
  });
}
