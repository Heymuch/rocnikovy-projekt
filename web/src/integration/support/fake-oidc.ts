import { BehaviorSubject, of } from 'rxjs';

export interface TestUser {
  id: string;
  name: string;
  email: string;
  roles: string[];
}

// Stejní uživatelé jako v keycloak/realm-feicargo.json.
export const ADMIN: TestUser = {
  id: 'a1b05d0e-0000-4000-8000-000000000001',
  name: 'Albus Dumbledore',
  email: 'albus.dumbledore@example.com',
  roles: ['admin'],
};

export const CUSTOMER: TestUser = {
  id: 'a1b05d0e-0000-4000-8000-000000000002',
  name: 'Harry Potter',
  email: 'harry.potter@example.com',
  roles: ['customer'],
};

/**
 * Náhrada `OidcSecurityService`: jediná část přihlášení, která by potřebovala
 * běžící Keycloak. `AuthService`, guardy i navbar nad ní běží skutečné.
 */
export class FakeOidc {
  readonly isAuthenticated$;
  readonly userData$;

  readonly authorize = vi.fn();
  readonly logoff = vi.fn(() => of(null));

  constructor(private readonly user: TestUser | null) {
    this.isAuthenticated$ = new BehaviorSubject({ isAuthenticated: user !== null });
    this.userData$ = new BehaviorSubject({
      userData: user && { sub: user.id, name: user.name, email: user.email },
    });
  }

  checkAuth() {
    return of({ isAuthenticated: this.user !== null });
  }

  getAccessToken() {
    return of(this.user ? 'test-token' : '');
  }

  getPayloadFromAccessToken() {
    return of(this.user && { sub: this.user.id, roles: this.user.roles });
  }

  getConfiguration() {
    return of({ authority: 'http://keycloak.test/realms/feicargo', clientId: 'feicargo-web' });
  }
}
