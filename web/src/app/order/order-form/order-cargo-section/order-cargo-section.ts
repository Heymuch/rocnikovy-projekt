import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import {
  MatError,
  MatFormField,
  MatHint,
  MatInput,
  MatLabel,
  MatSuffix,
} from '@angular/material/input';
import { TranslatePipe } from '@ngx-translate/core';

import { CargoTypeSelect } from 'src/app/cargo/cargo-type-select/cargo-type-select';
import { ValidationErrorPipe } from 'src/app/commons/error/validation-error.pipe';
import { refreshOnControlEvents } from 'src/app/commons/form/refresh-on-control-events';
import { ORDER_VALIDATION } from 'src/app/order/order.validation';

/** Karta formuláře objednávky: název, typ zboží, objem a hmotnost. */
@Component({
  selector: 'app-order-cargo-section',
  imports: [
    MatCardModule,
    MatIconModule,
    MatFormField,
    MatLabel,
    MatInput,
    MatHint,
    MatError,
    MatSuffix,
    ReactiveFormsModule,
    TranslatePipe,
    ValidationErrorPipe,
    CargoTypeSelect,
  ],
  templateUrl: './order-cargo-section.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  // Karta se v mřížce formuláře chová jako přímý potomek.
  host: { style: 'display: contents' },
})
export class OrderCargoSection {
  protected readonly validation = ORDER_VALIDATION;

  readonly name = input.required<FormControl<string | null>>();
  readonly cargoTypeId = input.required<FormControl<number | null>>();
  readonly volume = input.required<FormControl<number | null>>();
  readonly weight = input.required<FormControl<number | null>>();

  constructor() {
    refreshOnControlEvents(() => [this.name(), this.volume(), this.weight()]);
  }
}
