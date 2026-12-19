import { TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  provideRouter,
  Router,
  RouterStateSnapshot,
  UrlTree,
} from '@angular/router';
import { OidcSecurityService } from 'angular-auth-oidc-client';
import { firstValueFrom, Observable, of } from 'rxjs';

import { roleGuard } from './auth.guard';
import { AuthService } from './auth.service';
import { consumeReturnUrl } from './return-url';

describe('roleGuard', () => {
  let login: ReturnType<typeof vi.fn>;

  function setup(isAuthenticated: boolean, roles: string[]) {
    login = vi.fn();

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: OidcSecurityService, useValue: { isAuthenticated$: of({ isAuthenticated }) } },
        {
          provide: AuthService,
          useValue: { login, hasRole: (role: string) => roles.includes(role) },
        },
      ],
    });
  }

  function runGuard(requiredRoles: string[] | undefined, url = '/order-overview') {
    const route = {
      data: requiredRoles ? { roles: requiredRoles } : {},
    } as unknown as ActivatedRouteSnapshot;
    const state = { url } as RouterStateSnapshot;

    const result = TestBed.runInInjectionContext(() => roleGuard(route, state));
    return firstValueFrom(result as Observable<boolean | UrlTree>);
  }

  beforeEach(() => sessionStorage.clear());

  it('nepřihlášeného pošle na přihlášení a zapamatuje si cílovou stránku', async () => {
    setup(false, []);

    expect(await runGuard(['customer'], '/order-overview/123')).toBe(false);
    expect(login).toHaveBeenCalled();
    expect(consumeReturnUrl()).toBe('/order-overview/123');
  });

  it('zákazníka pustí na zákaznickou stránku', async () => {
    setup(true, ['customer']);

    expect(await runGuard(['customer', 'admin'])).toBe(true);
    expect(login).not.toHaveBeenCalled();
  });

  it('zákazníka nepustí do administrace a přesměruje ho na úvod', async () => {
    setup(true, ['customer']);

    const result = await runGuard(['admin'], '/users');

    expect(result).toBeInstanceOf(UrlTree);
    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/');
  });

  it('admina pustí do administrace', async () => {
    setup(true, ['admin']);

    expect(await runGuard(['admin'], '/train-overview')).toBe(true);
  });

  it('stránku bez požadovaných rolí pustí každého přihlášeného', async () => {
    setup(true, []);

    expect(await runGuard(undefined)).toBe(true);
  });
});
