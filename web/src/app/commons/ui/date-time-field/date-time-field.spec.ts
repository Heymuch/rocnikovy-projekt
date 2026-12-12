import { TestBed } from '@angular/core/testing';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { ErrorStateMatcher, MatDateFormats } from '@angular/material/core';
import { provideDateFnsAdapter } from '@angular/material-date-fns-adapter';
import { provideTranslateService } from '@ngx-translate/core';

import { DateTimeControls, DateTimeField } from './date-time-field';

const DATE_FORMATS: MatDateFormats = {
  parse: {
    dateInput: ['d. M. yyyy'],
    timeInput: ['HH:mm'],
  },
  display: {
    dateInput: 'd. M. yyyy',
    monthYearLabel: 'LLL yyyy',
    dateA11yLabel: 'PP',
    monthYearA11yLabel: 'LLLL yyyy',
    timeInput: 'HH:mm',
    timeOptionLabel: 'HH:mm',
  },
};

const alwaysErrorMatcher: ErrorStateMatcher = { isErrorState: () => true };

function createGroup(): FormGroup<DateTimeControls> {
  return new FormGroup({
    date: new FormControl<Date | null>(null, Validators.required),
    time: new FormControl<Date | null>(null, Validators.required),
  });
}

describe('DateTimeField', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [DateTimeField],
      providers: [provideTranslateService(), provideDateFnsAdapter(DATE_FORMATS)],
    });
  });

  function setup(group = createGroup()) {
    const fixture = TestBed.createComponent(DateTimeField);
    fixture.componentRef.setInput('heading', 'order.field.preferredDeparture');
    fixture.componentRef.setInput('group', group);

    return { fixture, group, element: fixture.nativeElement as HTMLElement };
  }

  it('vykreslí nadpis a pole pro datum i čas', async () => {
    const { fixture, element } = setup();
    await fixture.whenStable();

    expect(element.querySelector('h3')?.textContent).toContain('order.field.preferredDeparture');
    expect(element.querySelectorAll('input')).toHaveLength(2);
  });

  it('po dotyku prázdného povinného pole ukáže chybu kontrolky', async () => {
    const { fixture, group, element } = setup();
    await fixture.whenStable();

    group.controls.date.markAsTouched();
    await fixture.whenStable();

    expect(element.querySelector('mat-error')?.textContent).toContain('validation.required');
  });

  it('chybu celého formuláře ukáže, když ji kontrolka sama nemá', async () => {
    const group = createGroup();
    group.controls.time.setValidators(null);

    const { fixture, element } = setup(group);
    fixture.componentRef.setInput('timeErrorMatcher', alwaysErrorMatcher);
    fixture.componentRef.setInput('timeExtraError', { key: 'validation.departureBeforeOriginal' });
    await fixture.whenStable();

    expect(element.querySelector('mat-error')?.textContent).toContain(
      'validation.departureBeforeOriginal',
    );
  });
});
