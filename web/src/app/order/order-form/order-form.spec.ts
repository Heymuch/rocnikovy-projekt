import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { MAT_DATE_LOCALE, MatDateFormats } from '@angular/material/core';
import { provideDateFnsAdapter } from '@angular/material-date-fns-adapter';
import { provideTranslateService } from '@ngx-translate/core';
import { cs } from 'date-fns/locale';

import { OrderForm } from './order-form';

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

const daysFromNow = (days: number): Date => {
  const date = new Date();
  date.setHours(0, 0, 0, 0);
  date.setDate(date.getDate() + days);
  return date;
};

describe('OrderForm', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [OrderForm],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideTranslateService(),
        { provide: MAT_DATE_LOCALE, useValue: cs },
        provideDateFnsAdapter(DATE_FORMATS),
      ],
    });
  });

  async function setup() {
    const fixture = TestBed.createComponent(OrderForm);
    await fixture.whenStable();

    return {
      fixture,
      form: fixture.componentInstance.formGroup,
      element: fixture.nativeElement as HTMLElement,
    };
  }

  it('vykreslí sekce zboží, trasy a termínů', async () => {
    const { element } = await setup();

    expect(element.querySelector('app-order-cargo-section')).not.toBeNull();
    expect(element.querySelector('app-order-route-section')).not.toBeNull();
    expect(element.querySelector('app-order-dates-section')).not.toBeNull();
    expect(element.querySelectorAll('app-date-time-field')).toHaveLength(2);
  });

  it('prázdný formulář nejde odeslat', async () => {
    const { element } = await setup();

    const submit = element.querySelector<HTMLButtonElement>('button[type="submit"]');

    expect(submit?.disabled).toBe(true);
  });

  it('název tvořený jen mezerami je neplatný', async () => {
    const { form } = await setup();

    form.controls.name.setValue('   ');
    expect(form.controls.name.hasError('notBlank')).toBe(true);

    form.controls.name.setValue('Dřevo do Brna');
    expect(form.controls.name.valid).toBe(true);
  });

  it('nejbližší příjezd se řídí zvoleným dnem odjezdu', async () => {
    const { fixture, form } = await setup();
    const { preferredDeparture, preferredArrival } = form.controls;

    preferredDeparture.controls.date.setValue(daysFromNow(30));

    // Okno pro příjezd jsou 3 dny: o den později je ještě brzy, o 4 dny už stačí.
    preferredArrival.controls.date.setValue(daysFromNow(31));
    await fixture.whenStable();
    expect(preferredArrival.controls.date.hasError('matDatepickerMin')).toBe(true);

    preferredArrival.controls.date.setValue(daysFromNow(34));
    await fixture.whenStable();
    expect(preferredArrival.controls.date.hasError('matDatepickerMin')).toBe(false);
  });
});
