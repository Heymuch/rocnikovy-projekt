import { Injectable, inject, computed } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { filter, map, of, startWith, switchMap } from 'rxjs';
import { EventTypes, OidcSecurityService, PublicEventsService } from 'angular-auth-oidc-client';
import { LanguageService } from 'src/app/commons/i18n/language.service';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly oidc = inject(OidcSecurityService);
  private readonly events = inject(PublicEventsService);
  private readonly language = inject(LanguageService);

  readonly isAuthenticated = toSignal(
    this.oidc.isAuthenticated$.pipe(map((res) => res.isAuthenticated)),
    { initialValue: false }
  );

  readonly userData = toSignal(
    this.oidc.userData$.pipe(map((res) => res.userData)),
    { initialValue: null }
  );


  // Payload access tokenu dekóduje knihovna (správně řeší base64url i UTF-8 znaky ve jménech).
  private readonly tokenPayload = toSignal(
    this.events.registerForEvents().pipe(
      filter(
        (event) =>
          event.type === EventTypes.NewAuthenticationResult ||
          event.type === EventTypes.UserDataChanged
      ),
      startWith(null),
      switchMap(() => this.oidc.getAccessToken()),
      // Bez tokenu payload nečteme, knihovna by jinak do konzole logovala chybu.
      switchMap((token) => (token ? this.oidc.getPayloadFromAccessToken() : of(null)))
    ),
    { initialValue: null }
  );

  readonly roles = computed<string[]>(() => {
    const payload = this.tokenPayload();
    return payload?.roles ?? payload?.realm_access?.roles ?? [];
  });

  readonly isAdmin = computed(() => this.roles().includes('admin'));
  readonly isCustomer = computed(() => this.roles().includes('customer'));
  readonly username = computed(() => this.userData()?.name ?? this.userData()?.email ?? '');

  // Odkaz na správu účtu v Keycloaku (osobní údaje, heslo). Parametry `referrer`
  // zobrazí v konzoli účtu odkaz zpět do aplikace.
  readonly accountUrl = toSignal(
    this.oidc.getConfiguration().pipe(
      map((config) => {
        if (!config?.authority || !config.clientId) return null;
        const params = new URLSearchParams({
          referrer: config.clientId,
          referrer_uri: window.location.origin,
        });
        return `${config.authority}/account?${params}`;
      })
    ),
    { initialValue: null }
  );

  hasRole(role: string): boolean {
    return this.roles().includes(role);
  }

  login(): void {
    this.oidc.authorize(undefined, { customParams: this.keycloakParams() });
  }

  // `prompt=create` otevře v Keycloaku rovnou registrační formulář (podporováno od Keycloaku 26.1).
  register(): void {
    this.oidc.authorize(undefined, {
      customParams: { ...this.keycloakParams(), prompt: 'create' },
    });
  }

  logout(): void {
    this.oidc.logoff().subscribe();
  }

  // Přihlašovací a registrační stránka Keycloaku se zobrazí v aktuálním jazyce aplikace.
  private keycloakParams(): Record<string, string> {
    return { ui_locales: this.language.current() };
  }
}
