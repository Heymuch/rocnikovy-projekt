import { HttpHeaders } from '@angular/common/http';

export const INCLUDE_HEADER = 'X-Include';
export function includeHeaders(includes: readonly string[]): HttpHeaders {
  return includes.length > 0
    ? new HttpHeaders({ [INCLUDE_HEADER]: includes.join(',') })
    : new HttpHeaders();
}
