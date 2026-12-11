import { HttpHeaders } from '@angular/common/http';

/** Hlavička, kterou API rozšiřuje odpověď o související záznamy (stanice, vlaky, …). */
export const INCLUDE_HEADER = 'X-Include';

/**
 * Sestaví hlavičky s `X-Include` pro zadaná rozšíření.
 * Prázdný seznam nepošle hlavičku vůbec.
 */
export function includeHeaders(includes: readonly string[]): HttpHeaders {
  return includes.length > 0
    ? new HttpHeaders({ [INCLUDE_HEADER]: includes.join(',') })
    : new HttpHeaders();
}
