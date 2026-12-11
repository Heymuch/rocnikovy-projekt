/**
 * Zaindexuje záznamy podle `id`, aby je šlo dohledat bez opakovaného `find`.
 * Chybějící seznam (`extend` bez dané položky) dává prázdnou mapu.
 */
export function indexById<T extends { id: string | number }>(
  items: readonly T[] | null | undefined,
): Map<T['id'], T> {
  return new Map(items?.map((item): [T['id'], T] => [item.id, item]));
}
