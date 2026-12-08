import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { retry, throwError, timer } from 'rxjs';

/** Prodleva před opakováním požadavku. */
const RETRY_DELAY_MS = 500;

/**
 * GET požadavky na naše API zopakuje jednou, ale jen při přechodné chybě
 * (výpadek spojení nebo chyba serveru 5xx). Chyby 4xx (401, 403, 404…)
 * se neopakují – druhý pokus by dopadl stejně.
 *
 * Interceptor je v řetězci až za `apiErrorInterceptor`, takže globální
 * hláška se ukáže jen jednou, a to až když selže i opakování.
 */
export const retryInterceptor: HttpInterceptorFn = (req, next) => {
  // POST, PUT a DELETE neopakujeme – nejsou bezpečné k opakování.
  if (req.method !== 'GET' || !req.url.startsWith('/api')) {
    return next(req);
  }

  return next(req).pipe(
    retry({
      count: 1,
      delay: (error) => (isTransientError(error) ? timer(RETRY_DELAY_MS) : throwError(() => error)),
    }),
  );
};

function isTransientError(error: unknown): boolean {
  return error instanceof HttpErrorResponse && (error.status === 0 || error.status >= 500);
}
