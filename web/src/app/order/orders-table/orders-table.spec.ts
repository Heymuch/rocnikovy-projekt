import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { registerLocaleData } from '@angular/common';
import localeCs from '@angular/common/locales/cs';
import localeEnGb from '@angular/common/locales/en-GB';
import { provideDateFnsAdapter } from '@angular/material-date-fns-adapter';

import { OrdersTable } from './orders-table';
import { OrderOverview } from 'src/app/order/order';
import { OrderStatus } from 'src/app/order/order-status/order-status';

function order(partial: Partial<OrderOverview>): OrderOverview {
  return {
    id: 'o1',
    userId: 'u1',
    name: 'Test',
    code: 'ORD-1',
    status: OrderStatus.IN_QUEUE,
    totalPrice: 0,
    loadDate: '',
    unloadDate: '',
    preferredDeparture: '2026-12-10T08:00:00Z',
    preferredArrival: '2026-12-12T08:00:00Z',
    route: { id: 'r1', stationFrom: 's1', stationTo: 's2' },
    cargo: null as never,
    cargoType: null,
    ...partial,
  };
}

// Stejně jako v app.config.ts – pipe daytimeDisplay formátuje podle jazyka.
registerLocaleData(localeCs, 'cs-CZ');
registerLocaleData(localeEnGb, 'en-GB');

describe('OrdersTable – časy odjezdu a příjezdu', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [OrdersTable],
      providers: [provideRouter([]), provideTranslateService(), provideDateFnsAdapter()],
    });
  });

  function render(orders: OrderOverview[]): HTMLElement[] {
    const fixture = TestBed.createComponent(OrdersTable);
    fixture.componentRef.setInput('orders', orders);
    fixture.detectChanges();
    return Array.from(fixture.nativeElement.querySelectorAll('tr.mat-mdc-row'));
  }

  const cell = (row: HTMLElement, col: string) => row.querySelector(`.mat-column-${col}`)!;

  it('objednávka ve frontě ukazuje preferované časy s popiskem', () => {
    const [row] = render([order({})]);

    expect(cell(row, 'departure').textContent).toContain('10. 12. 2026');
    expect(cell(row, 'arrival').textContent).toContain('12. 12. 2026');
    expect(cell(row, 'departure').querySelector('.time-hint')).not.toBeNull();
  });

  it('potvrzená objednávka ukazuje skutečné časy vlaku bez popisku', () => {
    const [row] = render([
      order({
        status: OrderStatus.CONFIRMED,
        trainSetId: 't1',
        trainSet: {
          id: 't1',
          code: 'TRAIN-2026-ABC123',
          departureDate: '2026-12-11T06:00:00Z',
          arrivalDate: '2026-12-11T20:00:00Z',
        },
      }),
    ]);

    expect(cell(row, 'departure').textContent).toContain('11. 12. 2026');
    expect(cell(row, 'departure').textContent).not.toContain('10. 12. 2026');
    expect(cell(row, 'arrival').textContent).toContain('11. 12. 2026');
    expect(cell(row, 'departure').querySelector('.time-hint')).toBeNull();
    expect(cell(row, 'arrival').querySelector('.time-hint')).toBeNull();
  });
});
