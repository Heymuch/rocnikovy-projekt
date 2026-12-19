import { HttpErrorResponse } from '@angular/common/http';
export type ErrorKeyByStatus = Partial<Record<number, string>>;

export function apiErrorText(error: unknown): string {
  if (!(error instanceof HttpErrorResponse)) return '';

  const body = error.error;
  if (typeof body === 'string') return body;
  if (body && typeof body === 'object' && typeof body.message === 'string') return body.message;
  return '';
}

export function isAccountBlocked(error: unknown): boolean {
  return (
    error instanceof HttpErrorResponse &&
    error.status === 403 &&
    /blocked/i.test(apiErrorText(error))
  );
}

export function apiErrorKey(
  error: unknown,
  fallback: string,
  byStatus: ErrorKeyByStatus = {},
): string {
  if (!(error instanceof HttpErrorResponse)) return fallback;
  if (isAccountBlocked(error)) return 'common.errors.blocked';

  return byStatus[error.status] ?? fallback;
}

export function globalApiErrorKey(error: unknown): string | null {
  if (!(error instanceof HttpErrorResponse)) return null;
  if (error.status === 401) return 'common.errors.unauthorized';
  if (isAccountBlocked(error)) return 'common.errors.blocked';
  if (error.status === 0) return 'common.errors.network';
  if (error.status >= 500) return 'common.errors.server';
  return null;
}
