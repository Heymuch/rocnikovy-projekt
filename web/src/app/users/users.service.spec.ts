import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { UsersService } from './users.service';

describe('UsersService', () => {
  let service: UsersService;
  let backend: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(UsersService);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  it('vyhledání pošle stránkování', () => {
    service.searchUsers(1, 25).subscribe();

    const req = backend.expectOne((r) => r.url === '/api/users/search');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('page')).toBe('1');
    expect(req.request.params.get('size')).toBe('25');
    req.flush({});
  });

  it('blokace pošle PATCH s novým stavem', () => {
    service.setBlocked('u1', true).subscribe();

    const req = backend.expectOne('/api/users/u1/block');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ isBlocked: true });
    req.flush(null);
  });

  it('ID uživatele v URL zakóduje', () => {
    service.setBlocked('a/b', false).subscribe();

    const req = backend.expectOne('/api/users/a%2Fb/block');
    expect(req.request.body).toEqual({ isBlocked: false });
    req.flush(null);
  });
});
