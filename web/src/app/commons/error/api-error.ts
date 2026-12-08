import { HttpErrorResponse } from '@angular/common/http';

/**
 * Pomocné funkce pro převod chyb z API na překladové klíče.
 *
 * Backend vrací chyby buď jako prostý text („Order not found.“),
 * nebo jako JSON `{ message }` (StatusPages). Většinou stačí rozlišit
 * HTTP status; zablokovaný účet (403) se ale od ostatních 403 liší
 * jen textem zprávy.
 */

/** Konkrétní překladové klíče pro jednotlivé HTTP statusy, např. `{ 409: 'order.form.conflict' }`. */
export type ErrorKeyByStatus = Partial<Record<number, string>>;

/** Text chybové zprávy z těla odpovědi (prostý text nebo `{ message }`). */
export function apiErrorText(error: unknown): string {
  if (!(error instanceof HttpErrorResponse)) return '';

  const body = error.error;
  if (typeof body === 'string') return body;
  if (body && typeof body === 'object' && typeof body.message === 'string') return body.message;
  return '';
}

/** 403 „Your account has been blocked.“ z UserAccessPlugin na backendu. */
export function isAccountBlocked(error: unknown): boolean {
  return (
    error instanceof HttpErrorResponse &&
    error.status === 403 &&
    /blocked/i.test(apiErrorText(error))
  );
}

/**
 * Vybere překladový klíč pro chybu z API.
 *
 * Pořadí: zablokovaný účet → konkrétní klíč pro status → `fallback`.
 * Obecné stavy (401, 5xx, výpadek spojení) hlásí globálně
 * `apiErrorInterceptor`, proto pro ně tady zůstává `fallback`
 * („Nepodařilo se načíst…“) a hláška se nezobrazí dvakrát stejně.
 */
export function apiErrorKey(
  error: unknown,
  fallback: string,
  byStatus: ErrorKeyByStatus = {},
): string {
  if (!(error instanceof HttpErrorResponse)) return fallback;
  if (isAccountBlocked(error)) return 'common.errors.blocked';

  return byStatus[error.status] ?? fallback;
}

/**
 * Klíč hlášky pro chyby, které hlásí globálně `apiErrorInterceptor`
 * (401, zablokovaný účet, 5xx, výpadek spojení), jinak `null`.
 * Komponenty, které chyby ukazují snackbarem, podle toho poznají,
 * že hlášku už zobrazil interceptor, a nepřepíšou ji obecnou.
 */
export function globalApiErrorKey(error: unknown): string | null {
  if (!(error instanceof HttpErrorResponse)) return null;
  if (error.status === 401) return 'common.errors.unauthorized';
  if (isAccountBlocked(error)) return 'common.errors.blocked';
  if (error.status === 0) return 'common.errors.network';
  if (error.status >= 500) return 'common.errors.server';
  return null;
}
