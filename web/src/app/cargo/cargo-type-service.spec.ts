import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { CargoTypeService } from './cargo-type-service';

describe('CargoTypeService', () => {
  it('načte všechny typy zboží a vrátí rovnou seznam', () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    const backend = TestBed.inject(HttpTestingController);

    let result: unknown;
    TestBed.inject(CargoTypeService)
      .getAll()
      .subscribe((types) => (result = types));

    const req = backend.expectOne('/api/cargo-types/all');
    expect(req.request.method).toBe('GET');
    req.flush({
      items: [
        { id: 1, name: 'WOOD' },
        { id: 2, name: 'COAL' },
      ],
    });

    expect(result).toEqual([
      { id: 1, name: 'WOOD' },
      { id: 2, name: 'COAL' },
    ]);
    backend.verify();
  });
});
