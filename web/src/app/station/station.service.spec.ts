import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { StationService } from './station.service';

describe('StationService', () => {
  let service: StationService;
  let backend: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(StationService);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  it('hledaný text ořízne o mezery', () => {
    service.searchStations({ pageNumber: 0, pageSize: 20, query: '  Pardubice ' }).subscribe();

    const req = backend.expectOne((r) => r.url === '/api/stations/search');
    expect(req.request.params.get('query')).toBe('Pardubice');
    expect(req.request.params.get('page')).toBe('0');
    expect(req.request.params.get('size')).toBe('20');
    req.flush({});
  });

  it('prázdný text nebo jen mezery parametr `query` nepošle', () => {
    service.searchStations({ pageNumber: 0, pageSize: 20, query: '   ' }).subscribe();
    service.searchStations({ pageNumber: 0, pageSize: 20 }).subscribe();

    const requests = backend.match((r) => r.url === '/api/stations/search');
    expect(requests).toHaveLength(2);
    requests.forEach((req) => {
      expect(req.request.params.has('query')).toBe(false);
      req.flush({});
    });
  });
});
