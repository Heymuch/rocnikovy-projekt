import {
  ChangeDetectionStrategy,
  Component,
  EventEmitter,
  Input,
  Output,
  OnChanges,
  SimpleChanges,
  inject,
  signal
} from '@angular/core';

import {
  MatError,
  MatFormField,
  MatHint,
  MatInput,
  MatLabel,
  MatSuffix
} from '@angular/material/input';

import {
  FormBuilder,
  FormControl,
  ReactiveFormsModule,
  Validators
} from '@angular/forms';

import { ORDER_VALIDATION } from 'src/app/order/order.validation';
import { ValidationErrorPipe } from 'src/app/commons/error/validation-error.pipe';
import { TranslatePipe } from '@ngx-translate/core';
import { CargoTypeSelect } from 'src/app/cargo/cargo-type-select/cargo-type-select';
import { StationCombobox } from 'src/app/station/station-combobox/station-combobox';

import {
  MatDatepicker,
  MatDatepickerInput,
  MatDatepickerToggle
} from '@angular/material/datepicker';

import {
  MatTimepicker,
  MatTimepickerInput,
  MatTimepickerToggle
} from '@angular/material/timepicker';

import {
  arrivalAfterDepartureValidator,
  ArrivalErrorStateMatcher,
  combineDateAndTime,
  differentStationsValidator,
  getMinDepartureDate,
  minDepartureDateValidator
} from 'src/app/order/order.validators';

import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatButton } from '@angular/material/button';

import {
  OrderCalculateRequestDTO,
  OrderCreateRequestDTO,
  OrderDetail
} from 'src/app/order/order';

import { StationDTO } from 'src/app/station/station';

export interface OrderFormCalculation {
  request: OrderCalculateRequestDTO;
  order: OrderCreateRequestDTO;
  stationFromName: string;
  stationToName: string;
}

@Component({
  selector: 'app-order-form',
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
  ],
  templateUrl: './order-form.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  styleUrl: './order-form.scss',
})
export class OrderForm implements OnChanges {

  readonly #fb = inject(FormBuilder);

  protected readonly validation = ORDER_VALIDATION;

  protected readonly minDate = getMinDepartureDate();

  protected readonly arrivalErrorMatcher =
    new ArrivalErrorStateMatcher();

  readonly selectedStationFrom =
    signal<StationDTO | null>(null);

  readonly selectedStationTo =
    signal<StationDTO | null>(null);

  @Input() initialOrder: OrderDetail | null = null;

  @Input() isCalculating = false;

  @Input() error: string | null = null;

  @Output() calculateRequested =
    new EventEmitter<OrderFormCalculation>();

  @Output() cancelRequested =
    new EventEmitter<void>();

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
      time: this.#fb.control<Date | null>(null, [
        Validators.required
      ]),
    }),

    preferredArrival: this.#fb.group({
      date: this.#fb.control<Date | null>(null, [
        Validators.required,
        minDepartureDateValidator(),
      ]),
      time: this.#fb.control<Date | null>(null, [
        Validators.required
      ]),
    }),

    cargo: this.#fb.group({
      cargoTypeId: this.#fb.control<number | null>(null, [
        Validators.required
      ]),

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
  }, {
    validators: [
      arrivalAfterDepartureValidator,
      differentStationsValidator
    ]
  });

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
      departure instanceof Date &&
      departure.getTime() > this.minDate.getTime()
        ? departure
        : this.minDate;

    // Příjezd nejdříve N dní po odjezdu.
    // Přesnou kontrolu včetně času provádí validátor.
    const minArrival = new Date(base);

    minArrival.setDate(
      minArrival.getDate() +
      this.validation.dates.minTimeWindowDays
    );

    return minArrival;
  }

  ngOnChanges(changes: SimpleChanges): void {

    if (!changes['initialOrder'] || !this.initialOrder) {
      return;
    }

    const order = this.initialOrder;

    const departure = new Date(order.preferredDeparture);
    const arrival = new Date(order.preferredArrival);

    this.formGroup.patchValue({
      name: order.name,

      preferredDeparture: {
        date: departure,
        time: departure
      },

      preferredArrival: {
        date: arrival,
        time: arrival
      },

      cargo: {
        cargoTypeId: order.cargo?.cargoTypeId ?? null,
        volume: order.cargo?.volume ?? null,
        weight: order.cargo?.weight ?? null,
      },

      stationFrom: order.route?.stationFrom ?? null,
      stationTo: order.route?.stationTo ?? null,
    });

    this.selectedStationFrom.set(order.stationFrom);
    this.selectedStationTo.set(order.stationTo);

    // Po předvyplnění zkontrolujeme validitu formuláře.
    this.formGroup.updateValueAndValidity();

    // Zobrazíme případné validační chyby existující objednávky.
    if (this.formGroup.invalid) {
      this.formGroup.markAllAsTouched();
    }
  }

  protected calculate(): void {

    if (this.formGroup.invalid || this.isCalculating) {
      this.formGroup.markAllAsTouched();
      return;
    }

    const departure = combineDateAndTime(
      this.preferredDepartureDate.value,
      this.preferredDepartureTime.value
    );

    const arrival = combineDateAndTime(
      this.preferredArrivalDate.value,
      this.preferredArrivalTime.value
    );

    if (!departure || !arrival) {
      return;
    }

    const order: OrderCreateRequestDTO = {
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

    this.calculateRequested.emit({
      request: {
        stationFrom: order.route.stationFrom,
        stationTo: order.route.stationTo,
        cargoTypeId: order.cargo.cargoTypeId,
        volume: order.cargo.volume,
        weight: order.cargo.weight
      },

      order,

      stationFromName:
        this.selectedStationFrom()?.name ??
        this.initialOrder?.stationFrom?.name ?? '',

      stationToName:
        this.selectedStationTo()?.name ??
        this.initialOrder?.stationTo?.name ?? '',
    });
  }
}
