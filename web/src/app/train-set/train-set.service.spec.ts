import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { TrainSetsService } from './train-set.service';

describe('TrainSetsService', () => {
  let service: TrainSetsService;
  let backend: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(TrainSetsService);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  it('vyhledání pošle stránkování a rozšíří odpověď o stanice', () => {
    service.searchTrainSets({ pageNumber: 1, pageSize: 10 }).subscribe();

    const req = backend.expectOne((r) => r.url === '/api/train-sets/search');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('page')).toBe('1');
    expect(req.request.params.get('size')).toBe('10');
    expect(req.request.headers.get('X-Include')).toBe('station');
    req.flush({});
  });

  it('detail si vyžádá vše potřebné pro stránku vlaku', () => {
    service.getTrainSetDetail('t1').subscribe();

    const req = backend.expectOne('/api/train-sets/t1');
    expect(req.request.headers.get('X-Include')).toBe(
      'locomotive,wagon,station,cargoType,railwayNode',
    );
    req.flush({});
  });

  it('ruční sestavení vlaků pošle POST a vrátí souhrn', () => {
    let result: unknown;
    service.assembleTrainSets().subscribe((r) => (result = r));

    const req = backend.expectOne('/api/train-sets/assemble');
    expect(req.request.method).toBe('POST');

    const summary = {
      createdTrainSetsCount: 1,
      assignedOrdersCount: 2,
      createdTrainSetCodes: ['VL-001'],
    };
    req.flush(summary);
    expect(result).toEqual(summary);
  });
});
