import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { MatError, MatFormField, MatHint, MatInput, MatLabel, MatSuffix } from '@angular/material/input';
import { FormBuilder, FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { ORDER_VALIDATION } from 'src/app/order/order.validation';
import { ValidationErrorPipe } from 'src/app/commons/error/validation-error.pipe';
import { TranslatePipe } from '@ngx-translate/core';
import { CargoTypeSelect } from 'src/app/cargo/cargo-type-select/cargo-type-select';
import { StationCombobox } from 'src/app/station/station-combobox/station-combobox';
import { MatDatepicker, MatDatepickerInput, MatDatepickerToggle } from '@angular/material/datepicker';
import { MatTimepicker, MatTimepickerInput, MatTimepickerToggle } from '@angular/material/timepicker';
import {
  arrivalAfterDepartureValidator,
  ArrivalErrorStateMatcher, combineDateAndTime, differentStationsValidator,
  getMinDepartureDate,
  minDepartureDateValidator
} from 'src/app/order/order.validators';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatButton } from '@angular/material/button';
import { NewOrderStore } from 'src/app/order/new-order/new-order.store';
import { Router } from '@angular/router';
import { OrderCalculateRequestDTO, OrderCreateRequestDTO } from 'src/app/order/order';
import { RouteMap } from 'src/app/commons/route-map/route-map';
import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { LanguageService } from 'src/app/commons/i18n/language.service';
import { StationDTO } from 'src/app/station/station';

@Component({
  selector: 'app-new-order',
  imports: [
    MatFormField,
    MatLabel,
    MatInput,
    ReactiveFormsModule,
    MatHint,
    MatError,
    MatSuffix,
    ValidationErrorPipe,
    TranslatePipe,
    CargoTypeSelect,
    StationCombobox,
    MatDatepickerInput,
    MatDatepickerToggle,
    MatDatepicker,
    MatTimepickerInput,
    MatTimepickerToggle,
    MatTimepicker,
    MatCardModule,
    MatIconModule,
    MatButton,
    RouteMap,
    DecimalPipe,
    CurrencyPipe,
  ],
  providers: [NewOrderStore],
  templateUrl: './new-order.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  styleUrl: './new-order.scss',
})
export class NewOrder {
  readonly #fb = inject(FormBuilder);
  readonly #router = inject(Router);

  readonly store = inject(NewOrderStore);
  protected readonly language = inject(LanguageService);

  protected readonly validation = ORDER_VALIDATION;
  protected readonly minDate = getMinDepartureDate();
  protected readonly arrivalErrorMatcher = new ArrivalErrorStateMatcher();
  protected readonly selectedStationFrom = signal<StationDTO | null>(null);
  protected readonly selectedStationTo = signal<StationDTO | null>(null);

  readonly formGroup = this.#fb.group({
    name: this.#fb.control<string | null>(null, [
      Validators.required,
      Validators.maxLength(this.validation.name.maxLength),
    ]),
      preferredDeparture: this.#fb.group({
        date: this.#fb.control<Date | null>(null, [
          Validators.required,
          minDepartureDateValidator(),
        ]),
        time: this.#fb.control<Date | null>(null, [Validators.required]),
      }),
      preferredArrival: this.#fb.group({
        date: this.#fb.control<Date | null>(null, [
          Validators.required,
          minDepartureDateValidator(),
        ]),
        time: this.#fb.control<Date | null>(null, [Validators.required]),
      }),
    cargo: this.#fb.group({
      cargoTypeId: this.#fb.control<number | null>(null, [Validators.required]),
      volume: this.#fb.control<number | null>(null, [
        Validators.required,
        Validators.min(this.validation.cargo.volume.min),
        Validators.max(this.validation.cargo.volume.max),
      ]),
      weight: this.#fb.control<number | null>(null, [
        Validators.required,
        Validators.min(this.validation.cargo.weight.min),
        Validators.max(this.validation.cargo.weight.max),
      ]),
    }),
      stationFrom: this.#fb.control<string | null>(null, [
        Validators.required
      ]),
      stationTo: this.#fb.control<string | null>(null, [
        Validators.required
      ]),
  },
    { validators: [arrivalAfterDepartureValidator, differentStationsValidator] },
    );

  get name(): FormControl<string | null> {
    return this.formGroup.controls.name;
  }

  get preferredDepartureDate(): FormControl<Date | null> {
    return this.formGroup.controls.preferredDeparture.controls.date;
  }

  get preferredDepartureTime(): FormControl<Date | null> {
    return this.formGroup.controls.preferredDeparture.controls.time;
  }

  get preferredArrivalDate(): FormControl<Date | null> {
    return this.formGroup.controls.preferredArrival.controls.date;
  }

  get preferredArrivalTime(): FormControl<Date | null> {
    return this.formGroup.controls.preferredArrival.controls.time;
  }

  get cargoTypeId(): FormControl<number | null> {
    return this.formGroup.controls.cargo.controls.cargoTypeId;
  }

  get volume(): FormControl<number | null> {
    return this.formGroup.controls.cargo.controls.volume;
  }

  get weight(): FormControl<number | null> {
    return this.formGroup.controls.cargo.controls.weight;
  }

  get stationFrom(): FormControl<string | null> {
    return this.formGroup.controls.stationFrom;
  }

  get stationTo(): FormControl<string | null> {
    return this.formGroup.controls.stationTo;
  }


  protected get minArrivalDate(): Date {
    const departure = this.preferredDepartureDate.value;
    const base =
      departure instanceof Date && departure.getTime() > this.minDate.getTime()
        ? departure
        : this.minDate;

    // Příjezd nejdříve N dní po odjezdu (přesnou kontrolu včetně času dělá arrivalAfterDepartureValidator)
    const minArrival = new Date(base);
    minArrival.setDate(minArrival.getDate() + this.validation.dates.minTimeWindowDays);
    return minArrival;
  }

  protected cancel(): void {
    this.#router.navigate(['/my-orders']);
  }

  protected calculate(): void {
    if (this.formGroup.invalid || this.store.isCalculating()) {
      this.formGroup.markAllAsTouched();
      return;
    }

    const payload: OrderCalculateRequestDTO = {
      stationFrom: this.stationFrom.value!,
      stationTo: this.stationTo.value!,
      cargoTypeId: this.cargoTypeId.value!,
      volume: this.volume.value!,
      weight: this.weight.value!,
    };

    this.store.calculateOrder(payload);
  }

  protected submitOrder(): void {
    if (this.formGroup.invalid || this.store.isSubmitting()) {
      return;
    }

    const departure = combineDateAndTime(
      this.preferredDepartureDate.value,
      this.preferredDepartureTime.value,
    );
    const arrival = combineDateAndTime(
      this.preferredArrivalDate.value,
      this.preferredArrivalTime.value,
    );

    if (!departure || !arrival) {
      return;
    }


    const payload: OrderCreateRequestDTO = {
      name: this.name.value!.trim(),
      preferredDeparture: departure.toISOString(),
      preferredArrival: arrival.toISOString(),
      route: {
        stationFrom: this.stationFrom.value!,
        stationTo: this.stationTo.value!,
      },
      cargo: {
        cargoTypeId: this.cargoTypeId.value!,
        volume: this.volume.value!,
        weight: this.weight.value!,
      },
    };
    this.store.createOrder(payload);
  }
}
