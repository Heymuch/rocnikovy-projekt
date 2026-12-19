import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { retry, throwError, timer } from 'rxjs';

const RETRY_DELAY_MS = 500;

export const retryInterceptor: HttpInterceptorFn = (req, next) => {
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
