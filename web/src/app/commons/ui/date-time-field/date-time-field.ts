import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { ErrorStateMatcher } from '@angular/material/core';
import {
  MatDatepicker,
  MatDatepickerInput,
  MatDatepickerToggle,
} from '@angular/material/datepicker';
import { MatError, MatFormField, MatInput, MatLabel, MatSuffix } from '@angular/material/input';
import {
  MatTimepicker,
  MatTimepickerInput,
  MatTimepickerToggle,
} from '@angular/material/timepicker';
import { TranslatePipe } from '@ngx-translate/core';

import {
  ValidationErrorPipe,
  ValidationErrorResult,
} from 'src/app/commons/error/validation-error.pipe';
import { refreshOnControlEvents } from 'src/app/commons/form/refresh-on-control-events';

export interface DateTimeControls {
  date: FormControl<Date | null>;
  time: FormControl<Date | null>;
}

@Component({
  selector: 'app-date-time-field',
  imports: [
    MatFormField,
    MatLabel,
    MatInput,
    MatError,
    MatSuffix,
    MatDatepickerInput,
    MatDatepickerToggle,
    MatDatepicker,
    MatTimepickerInput,
    MatTimepickerToggle,
    MatTimepicker,
    ReactiveFormsModule,
    TranslatePipe,
    ValidationErrorPipe,
  ],
  templateUrl: './date-time-field.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { style: 'display: block' },
})
export class DateTimeField {
  /** Překladový klíč nadpisu (nepoužité jméno `title`, aby se nezobrazoval jako tooltip). */
  readonly heading = input.required<string>();
  readonly group = input.required<FormGroup<DateTimeControls>>();

  readonly dateLabel = input('common.field.date');
  readonly timeLabel = input('common.field.time');

  /** Nejbližší vybratelný den v kalendáři. */
  readonly minDate = input<Date | null>(null);

  readonly dateErrorMatcher = input<ErrorStateMatcher>(inject(ErrorStateMatcher));
  readonly timeErrorMatcher = input<ErrorStateMatcher>(inject(ErrorStateMatcher));

  readonly dateExtraError = input<ValidationErrorResult | null>(null);
  readonly timeExtraError = input<ValidationErrorResult | null>(null);

  constructor() {
    refreshOnControlEvents(() => Object.values(this.group().controls));
  }
}
