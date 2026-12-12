import {
  ApplicationConfig,
  inject,
  LOCALE_ID,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { HttpClient, provideHttpClient, withInterceptors, withXhr } from '@angular/common/http';
import { registerLocaleData } from '@angular/common';
import localeCs from '@angular/common/locales/cs';
import localeEnGb from '@angular/common/locales/en-GB';
import { provideTranslateService } from '@ngx-translate/core';
import { provideTranslateHttpLoader } from '@ngx-translate/http-loader';

import { routes } from './app.routes';
import { apiErrorInterceptor } from 'src/app/commons/error/api-error.interceptor';
import {
  authInterceptor,
  OidcSecurityService,
  provideAuth,
  StsConfigLoader,
} from 'angular-auth-oidc-client';
import { authConfigLoaderFactory } from 'src/app/commons/config/auth-config.loader';

import { MAT_PAGINATOR_DEFAULT_OPTIONS, MatPaginatorIntl } from '@angular/material/paginator';
import { PaginatorIntl } from 'src/app/commons/paginator-intl';
import { MAT_DATE_LOCALE, MatDateFormats } from '@angular/material/core';
import { MAT_TIMEPICKER_CONFIG } from '@angular/material/timepicker';

import {
  DEFAULT_LANGUAGE,
  LanguageService,
  SUPPORTED_LANGUAGES,
} from 'src/app/commons/i18n/language.service';
import { consumeReturnUrl } from 'src/app/commons/auth/return-url';
import { map } from 'rxjs';
import { provideDateFnsAdapter } from '@angular/material-date-fns-adapter';
import { cs } from 'date-fns/locale';
import { retryInterceptor } from 'src/app/commons/error/retry.interceptor';

registerLocaleData(localeCs, 'cs-CZ');
registerLocaleData(localeEnGb, 'en-GB');

export const APP_DATE_FORMATS: MatDateFormats = {
  parse: {
    dateInput: ['d. M. yyyy', 'd.M.yyyy', 'd. M.', 'd.M.', 'dd/MM/yyyy', 'd/M/yyyy'],
    timeInput: ['HH:mm', 'H:mm'],
  },
  display: {
    dateInput: 'd. M. yyyy',
    monthYearLabel: 'LLL yyyy',
    dateA11yLabel: 'PP',
    monthYearA11yLabel: 'LLLL yyyy',
    timeInput: 'HH:mm',
    timeOptionLabel: 'HH:mm',
  },
};

export const appConfig: ApplicationConfig = {
  providers: [
    provideDateFnsAdapter(APP_DATE_FORMATS),
    { provide: MAT_DATE_LOCALE, useValue: cs },
    {
      provide: MAT_TIMEPICKER_CONFIG,
      useValue: { interval: '15m' },
    },
    {
      provide: MatPaginatorIntl,
      useClass: PaginatorIntl,
    },
    {
      provide: MAT_PAGINATOR_DEFAULT_OPTIONS,
      useValue: {
        pageSize: 10,
        pageSizeOptions: [5, 10, 25, 50],
        showFirstLastButtons: false,
      },
    },
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes, withComponentInputBinding()),
    provideHttpClient(
      withXhr(),
      withInterceptors([authInterceptor(), apiErrorInterceptor, retryInterceptor]),
    ),
    provideAuth({
      loader: {
        provide: StsConfigLoader,
        useFactory: authConfigLoaderFactory,
        deps: [HttpClient],
      },
    }),
    provideAppInitializer(() => {
      const oidc = inject(OidcSecurityService);
      return oidc.checkAuth().pipe(
        map(({ isAuthenticated }) => {
          // Návrat z Keycloaku: knihovna už z URL odstranila `?code=…`.
          // Cílovou adresu zapíšeme do adresního řádku ještě před první
          // navigací routeru, takže router rovnou otevře původní stránku.
          const returnUrl = consumeReturnUrl();
          if (isAuthenticated && returnUrl) {
            window.history.replaceState(window.history.state, '', returnUrl);
          }
        }),
      );
    }),
    provideTranslateService({
      loader: provideTranslateHttpLoader({ prefix: './i18n/', suffix: '.json' }),
      langs: [...SUPPORTED_LANGUAGES],
      fallbackLang: DEFAULT_LANGUAGE,
    }),
    provideAppInitializer(() => inject(LanguageService).init()),
    { provide: LOCALE_ID, useValue: 'cs-CZ' },
  ],
};
