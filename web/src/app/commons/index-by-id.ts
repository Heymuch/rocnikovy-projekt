export function indexById<T extends { id: string | number }>(
  items: readonly T[] | null | undefined,
): Map<T['id'], T> {
  return new Map(items?.map((item): [T['id'], T] => [item.id, item]));
}
