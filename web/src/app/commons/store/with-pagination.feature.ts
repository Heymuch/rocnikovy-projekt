import { computed } from '@angular/core';
import {
  patchState,
  signalStoreFeature,
  withComputed,
  withMethods,
  withState,
} from '@ngrx/signals';

import { apiErrorKey } from 'src/app/commons/error/api-error';

/** Stránka, kterou chceme načíst. */
export interface PageRequest {
  pageNumber: number;
  pageSize: number;
}

/** Údaje o stránkování z odpovědi API. */
export interface PageInfo {
  page: number;
  size: number;
  totalCount: number;
}

export interface PaginationState {
  page: number;
  size: number;
  totalCount: number;
  isLoading: boolean;
  /** Překladový klíč chyby načtení, `null` = bez chyby. */
  error: string | null;
}

export interface PaginationOptions {
  /** Počáteční velikost stránky. */
  pageSize?: number;
}

/**
 * Společný stav stránkovaných přehledů (objednávky, vlaky, uživatelé):
 * stránka, velikost, celkový počet, načítání a chyba.
 *
 * Store si ve svém `rxMethod` jen zavolá `_startLoading` před požadavkem
 * a `_setLoaded` / `_setFailed` po odpovědi. Samotná data si drží sám.
 */
export function withPagination(options: PaginationOptions = {}) {
  const initialState: PaginationState = {
    page: 0,
    size: options.pageSize ?? 10,
    totalCount: 0,
    isLoading: false,
    error: null,
  };

  return signalStoreFeature(
    withState<PaginationState>(initialState),

    withComputed(({ error }) => ({
      hasError: computed(() => error() !== null),
    })),

    withMethods((state) => ({
      _startLoading(request: PageRequest): void {
        patchState(state, {
          isLoading: true,
          error: null,
          page: request.pageNumber,
          size: request.pageSize,
        });
      },

      _setLoaded(info: PageInfo): void {
        patchState(state, {
          page: info.page,
          size: info.size,
          totalCount: info.totalCount,
          isLoading: false,
        });
      },

      _setFailed(error: unknown): void {
        patchState(state, {
          isLoading: false,
          error: apiErrorKey(error, 'common.state.loadError'),
        });
      },
    })),
  );
}
