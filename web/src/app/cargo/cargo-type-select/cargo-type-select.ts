import { Component, inject, input, ChangeDetectionStrategy } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatIcon } from '@angular/material/icon';
import { MatError, MatFormField, MatHint, MatLabel, MatSuffix } from '@angular/material/input';
import { MatOption, MatSelect } from '@angular/material/select';
import { TranslatePipe } from '@ngx-translate/core';
import { ValidationErrorPipe } from 'src/app/commons/error/validation-error.pipe';
import { refreshOnControlEvents } from 'src/app/commons/form/refresh-on-control-events';
import { CargoTypesStore } from 'src/app/cargo/cargo-types.store';

@Component({
  selector: 'app-cargo-type-select',
  imports: [
    MatLabel,
    MatSelect,
    MatFormField,
    MatIcon,
    MatSuffix,
    MatError,
    MatHint,
    MatOption,
    TranslatePipe,
    ValidationErrorPipe,
    ReactiveFormsModule,
  ],
  templateUrl: './cargo-type-select.html',
  styleUrl: './cargo-type-select.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CargoTypeSelect {
  protected readonly store = inject(CargoTypesStore);

  // Formulářová kontrolka předaná z nadřazeného formuláře
  readonly control = input.required<FormControl>();

  constructor() {
    this.store.load();
    refreshOnControlEvents(() => [this.control()]);
  }
}
