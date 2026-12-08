import { inject, Injector } from '@angular/core';
import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Router } from '@angular/router';
import { tap } from 'rxjs';
import { MatSnackBar } from '@angular/material/snack-bar';
import { TranslateService } from '@ngx-translate/core';

import { AuthService } from 'src/app/commons/auth/auth.service';
import { saveReturnUrl } from 'src/app/commons/auth/return-url';
import { globalApiErrorKey, isAccountBlocked } from 'src/app/commons/error/api-error';

/** Stejnou hlášku neukazujeme znovu dřív než za tuto dobu (např. `víc souběžných requestů` nebo víc souběžných requestů). */
const DEDUPE_MS = 4000;

let lastShown = { key: '', at: 0 };

/**
 * Globální hlášení chyb z našeho API, které nesouvisí s konkrétní akcí:
 *  - 401 – vypršelé přihlášení (s tlačítkem „Přihlásit se“),
 *  - 403 zablokovaný účet,
 *  - 5xx a výpadek spojení (status 0).
 *
 * Ostatní chyby (404, 409, běžné 403…) řeší jednotlivé stores
 * přes `apiErrorKey()` s konkrétní hláškou u dané akce.
 * Chybu interceptor jen ohlásí a pouští ji dál.
 */
export const apiErrorInterceptor: HttpInterceptorFn = (req, next) => {
  // Jen naše API – ne Keycloak (token, well-known) ani překlady.
  if (!req.url.startsWith('/api')) {
    return next(req);
  }

  const snackBar = inject(MatSnackBar);
  const translate = inject(TranslateService);
  // AuthService a Router si bereme až při kliknutí – AuthService přes OIDC
  // knihovnu závisí na HttpClientu a přímý inject by vytvořil cyklus.
  const injector = inject(Injector);

  return next(req).pipe(
    tap({
      error: (error: unknown) => {
        if (!(error instanceof HttpErrorResponse)) return;

        const key = globalApiErrorKey(error);
        if (!key) return;

        const now = Date.now();
        if (lastShown.key === key && now - lastShown.at < DEDUPE_MS) return;
        lastShown = { key, at: now };

        const isUnauthorized = error.status === 401;
        const ref = snackBar.open(
          translate.instant(key),
          translate.instant(isUnauthorized ? 'common.errors.login' : 'common.errors.close'),
          { duration: isUnauthorized || isAccountBlocked(error) ? 10000 : 6000 },
        );

        if (isUnauthorized) {
          ref.onAction().subscribe(() => {
            // Po přihlášení vrátit uživatele na stránku, kde byl.
            saveReturnUrl(injector.get(Router).url);
            injector.get(AuthService).login();
          });
        }
      },
    }),
  );
};
