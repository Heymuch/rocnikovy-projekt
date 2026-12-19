import { computed } from '@angular/core';
import {
  patchState,
  signalStoreFeature,
  withComputed,
  withMethods,
  withState,
} from '@ngrx/signals';

import { apiErrorKey } from 'src/app/commons/error/api-error';

export interface PageRequest {
  pageNumber: number;
  pageSize: number;
}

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
  pageSize?: number;
}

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
