import { HttpClient } from '@angular/common/http';
import { map } from 'rxjs';
import { StsConfigHttpLoader, StsConfigLoader } from 'angular-auth-oidc-client';

// Konfigurace prostředí načítaná za běhu z public/config.json.
// Při nasazení se přepíše jen tento soubor, aplikaci není potřeba znovu buildit.
interface RuntimeConfig {
  keycloakUrl: string;
  keycloakClientId: string;
}

export function authConfigLoaderFactory(http: HttpClient): StsConfigLoader {
  const config$ = http.get<RuntimeConfig>('config.json').pipe(
    map((config) => ({
      authority: config.keycloakUrl,
      clientId: config.keycloakClientId,
      redirectUrl: window.location.origin,
      postLogoutRedirectUri: window.location.origin,
      scope: 'openid profile email',
      responseType: 'code',
      silentRenew: true,
      useRefreshToken: true,
      secureRoutes: ['/api'],
    })),
  );

  return new StsConfigHttpLoader(config$);
}
