import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { OrdersService } from './order.service';
import { OrderCreateRequestDTO } from './order';

describe('OrdersService', () => {
  let service: OrdersService;
  let backend: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(OrdersService);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  const payload: OrderCreateRequestDTO = {
    name: 'Dřevo do Brna',
    preferredDeparture: '2026-12-20T08:00:00.000Z',
    preferredArrival: '2026-12-21T08:00:00.000Z',
    route: { stationFrom: 's1', stationTo: 's2' },
    cargo: { cargoTypeId: 3, volume: 50, weight: 20 },
  };

  it('vyhledání pošle stránkování a výchozí rozšíření pro přehled', () => {
    service.searchOrders({ pageNumber: 2, pageSize: 25 }).subscribe();

    const req = backend.expectOne((r) => r.url === '/api/orders/search');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('size')).toBe('25');
    expect(req.request.params.has('userId')).toBe(false);
    expect(req.request.headers.get('X-Include')).toBe('trainSet,cargoType,station');
    req.flush({});
  });

  it('vyhledání umí filtrovat podle uživatele a vlastní rozšíření', () => {
    service
      .searchOrders({ pageNumber: 0, pageSize: 10, userId: 'u1', includes: ['user'] })
      .subscribe();

    const req = backend.expectOne((r) => r.url === '/api/orders/search');
    expect(req.request.params.get('userId')).toBe('u1');
    expect(req.request.headers.get('X-Include')).toBe('user');
    req.flush({});
  });

  it('detail načte objednávku podle ID s rozšířeními', () => {
    service.getOrderDetail('o1', ['station', 'user']).subscribe();

    const req = backend.expectOne('/api/orders/o1');
    expect(req.request.method).toBe('GET');
    expect(req.request.headers.get('X-Include')).toBe('station,user');
    req.flush({});
  });

  it('výpočet ceny pošle POST a vyžádá si uzly trasy pro mapu', () => {
    const request = { stationFrom: 's1', stationTo: 's2', cargoTypeId: 3, volume: 50, weight: 20 };
    service.calculateOrder(request).subscribe();

    const req = backend.expectOne('/api/orders/calculate');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(request);
    expect(req.request.headers.get('X-Include')).toBe('railwayNode');
    req.flush({});
  });

  it('vytvoření pošle POST s daty objednávky', () => {
    service.createOrder(payload).subscribe();

    const req = backend.expectOne('/api/orders');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(payload);
    req.flush({});
  });

  it('úprava pošle PUT na konkrétní objednávku', () => {
    service.updateOrder('o1', payload).subscribe();

    const req = backend.expectOne('/api/orders/o1');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual(payload);
    req.flush({});
  });

  it('zrušení pošle POST na /cancel', () => {
    service.cancelOrder('o1').subscribe();

    const req = backend.expectOne('/api/orders/o1/cancel');
    expect(req.request.method).toBe('POST');
    req.flush(null);
  });
});
