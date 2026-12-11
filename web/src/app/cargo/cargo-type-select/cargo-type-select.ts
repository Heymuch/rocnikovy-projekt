import { Component, inject, input, ChangeDetectionStrategy } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatError, MatFormField, MatHint, MatLabel } from '@angular/material/input';
import { MatOption, MatSelect } from '@angular/material/select';
import { TranslatePipe } from '@ngx-translate/core';
import { ValidationErrorPipe } from 'src/app/commons/error/validation-error.pipe';
import { CargoTypesStore } from 'src/app/cargo/cargo-types.store';

@Component({
  selector: 'app-cargo-type-select',
  imports: [
    MatLabel,
    MatSelect,
    MatFormField,
    MatError,
    MatHint,
    MatOption,
    TranslatePipe,
    ValidationErrorPipe,
    ReactiveFormsModule,
  ],
  templateUrl: './cargo-type-select.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CargoTypeSelect {
  protected readonly store = inject(CargoTypesStore);

  // Formulářová kontrolka předaná z nadřazeného formuláře
  readonly control = input.required<FormControl>();

  constructor() {
    this.store.load();
  }
}
