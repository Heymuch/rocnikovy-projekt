import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { OidcSecurityService, PublicEventsService } from 'angular-auth-oidc-client';
import { EMPTY, of } from 'rxjs';

import { AuthService } from './auth.service';
import { LanguageService } from 'src/app/commons/i18n/language.service';

describe('AuthService', () => {
  let authorize: ReturnType<typeof vi.fn>;
  let getPayloadFromAccessToken: ReturnType<typeof vi.fn>;

  function setup(options: {
    token?: string;
    payload?: Record<string, unknown> | null;
    userData?: Record<string, unknown> | null;
    language?: 'cs' | 'en';
  }) {
    authorize = vi.fn();
    getPayloadFromAccessToken = vi.fn().mockReturnValue(of(options.payload ?? null));

    TestBed.configureTestingModule({
      providers: [
        {
          provide: OidcSecurityService,
          useValue: {
            isAuthenticated$: of({ isAuthenticated: !!options.token }),
            userData$: of({ userData: options.userData ?? null }),
            getAccessToken: () => of(options.token ?? ''),
            getPayloadFromAccessToken,
            getConfiguration: () =>
              of({ authority: 'http://localhost:8180/realms/feicargo', clientId: 'feicargo-web' }),
            authorize,
            logoff: () => EMPTY,
          },
        },
        { provide: PublicEventsService, useValue: { registerForEvents: () => EMPTY } },
        { provide: LanguageService, useValue: { current: signal(options.language ?? 'cs') } },
      ],
    });

    return TestBed.inject(AuthService);
  }

  it('role čte z payloadu, který dekóduje OIDC knihovna (ne vlastním atob)', () => {
    // Regrese bodu 1.1: jméno s diakritikou dřív rozbilo ruční dekódování tokenu.
    const auth = setup({
      token: 'token',
      payload: { name: 'Petr Dvořák', roles: ['customer'] },
    });

    expect(auth.roles()).toEqual(['customer']);
    expect(auth.isCustomer()).toBe(true);
    expect(auth.isAdmin()).toBe(false);
    expect(getPayloadFromAccessToken).toHaveBeenCalled();
  });

  it('když chybí claim `roles`, použije `realm_access.roles` z Keycloaku', () => {
    const auth = setup({ token: 'token', payload: { realm_access: { roles: ['admin'] } } });

    expect(auth.roles()).toEqual(['admin']);
    expect(auth.isAdmin()).toBe(true);
    expect(auth.hasRole('admin')).toBe(true);
    expect(auth.hasRole('customer')).toBe(false);
  });

  it('bez tokenu nemá žádné role a payload vůbec nečte', () => {
    const auth = setup({});

    expect(auth.roles()).toEqual([]);
    expect(getPayloadFromAccessToken).not.toHaveBeenCalled();
  });

  it('jako jméno uživatele zobrazí `name`, jinak e-mail', () => {
    expect(
      setup({ userData: { name: 'Harry Potter', email: 'harry@feicargo.cz' } }).username(),
    ).toBe('Harry Potter');

    TestBed.resetTestingModule();
    expect(setup({ userData: { email: 'harry@feicargo.cz' } }).username()).toBe(
      'harry@feicargo.cz',
    );
  });

  it('odkaz na správu účtu vede do Keycloaku s odkazem zpět do aplikace', () => {
    const url = new URL(setup({}).accountUrl()!);

    expect(url.origin + url.pathname).toBe('http://localhost:8180/realms/feicargo/account');
    expect(url.searchParams.get('referrer')).toBe('feicargo-web');
    expect(url.searchParams.get('referrer_uri')).toBe(window.location.origin);
  });

  it('přihlášení předá Keycloaku jazyk aplikace', () => {
    setup({ language: 'en' }).login();

    expect(authorize).toHaveBeenCalledWith(undefined, { customParams: { ui_locales: 'en' } });
  });

  it('registrace otevře rovnou registrační formulář (`prompt=create`)', () => {
    setup({ language: 'cs' }).register();

    expect(authorize).toHaveBeenCalledWith(undefined, {
      customParams: { ui_locales: 'cs', prompt: 'create' },
    });
  });
});
