import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { provideTranslateService } from '@ngx-translate/core';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';

import { apiErrorInterceptor } from './api-error.interceptor';
import { AuthService } from 'src/app/commons/auth/auth.service';

describe('apiErrorInterceptor', () => {
  let clock = Date.now();
  let http: HttpClient;
  let backend: HttpTestingController;
  let open: ReturnType<typeof vi.fn>;
  let login: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    // Každý test o minutu později, aby se hlášky nededuplikovaly mezi testy.
    clock += 60_000;
    vi.useFakeTimers();
    vi.setSystemTime(clock);

    open = vi.fn().mockReturnValue({ onAction: () => of(undefined) });
    login = vi.fn();

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([apiErrorInterceptor])),
        provideHttpClientTesting(),
        provideTranslateService(),
        provideRouter([]),
        { provide: MatSnackBar, useValue: { open } },
        { provide: AuthService, useValue: { login } },
      ],
    });

    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    backend.verify();
    vi.useRealTimers();
  });

  function fail(url: string, status: number, body: string | object = 'x'): unknown {
    let received: unknown;
    http.get(url).subscribe({ error: (e) => (received = e) });
    backend.expectOne(url).flush(body, { status, statusText: 'Error' });
    return received;
  }

  it('401 zobrazí hlášku s akcí „Přihlásit se“, která spustí login', () => {
    fail('/api/orders/search', 401);

    expect(open).toHaveBeenCalledWith(
      'common.errors.unauthorized',
      'common.errors.login',
      expect.anything(),
    );
    expect(login).toHaveBeenCalled();
  });

  it('403 zablokovaného účtu zobrazí hlášku o blokaci', () => {
    fail('/api/orders/search', 403, 'Your account has been blocked.');
    expect(open).toHaveBeenCalledWith(
      'common.errors.blocked',
      'common.errors.close',
      expect.anything(),
    );
  });

  it('5xx zobrazí hlášku o nedostupném serveru a chybu pustí dál', () => {
    const error = fail('/api/train-sets/search', 500);
    expect(open).toHaveBeenCalledWith(
      'common.errors.server',
      'common.errors.close',
      expect.anything(),
    );
    expect(error).toBeTruthy();
  });

  it('404, 409 a běžné 403 nechá na konkrétní obrazovce', () => {
    fail('/api/orders/1', 404);
    fail('/api/orders/1', 409);
    fail('/api/train-sets/search', 403, 'Admin access required.');
    expect(open).not.toHaveBeenCalled();
  });

  it('nereaguje na requesty mimo /api (např. Keycloak)', () => {
    fail('http://localhost:8180/realms/feicargo/protocol/openid-connect/token', 500);
    expect(open).not.toHaveBeenCalled();
  });

  it('stejnou hlášku neukáže dvakrát hned po sobě', () => {
    fail('/api/orders/search', 503);
    fail('/api/stations', 503);
    expect(open).toHaveBeenCalledTimes(1);
  });
});
