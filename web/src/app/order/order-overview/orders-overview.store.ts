import { inject } from '@angular/core';
import { switchMap, tap } from 'rxjs';
import { pipe } from 'rxjs';
import {OrderOverview, OrderOverviewResponseDTO} from 'src/app/order/order';
import {patchState, signalStore, withMethods, withState} from '@ngrx/signals';
import { ApiIncludes, OrderPageRequest, OrdersService } from 'src/app/order/order.service';
import {transformOrdersResponse} from 'src/app/order/order.transformer';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import {HttpErrorResponse} from '@angular/common/http';
import {tapResponse} from '@ngrx/operators';
import { AuthService } from 'src/app/commons/auth/auth.service';
import { apiErrorKey } from 'src/app/commons/error/api-error';

interface OrdersOverviewState {
  orders: OrderOverview[];
  isLoading: boolean;
  /** Překladový klíč chyby načtení, `null` = bez chyby. */
  error: string | null;
  page: number;
  size: number;
  totalCount: number;
}

const initialState: OrdersOverviewState = {
  orders: [],
  isLoading: false,
  error: null,
  page: 0,
  size: 10,
  totalCount: 0,
};

export const OrdersOverviewStore = signalStore(
  { providedIn: 'root' },
  withState(initialState),
  withMethods((state, ordersService = inject(OrdersService), authService = inject(AuthService)) => ({

    loadOrders: rxMethod<OrderPageRequest>(
      pipe(
        tap((request) => patchState(state, {
          isLoading: true,
          error: null,
          page: request.pageNumber,
          size: request.pageSize
        })),

        switchMap((request) => {
          const includes: ApiIncludes[] = [
            'trainSet',
            'cargoType',
            'station',
          ];

          if (authService.isAdmin()) {
            includes.push('user');
          }

          return ordersService
            .searchOrders({
              ...request,
              includes: request.includes ?? includes,
            })
            .pipe(
              tapResponse({
                next: (response: OrderOverviewResponseDTO) => {
                  const transformedOrders = transformOrdersResponse(response);

                  patchState(state, {
                    orders: transformedOrders,
                    totalCount: response.totalCount,
                    isLoading: false,
                  });
                },

                error: (err: HttpErrorResponse | Error) => {
                  console.error('Chyba při načítání objednávek:', err);

                  patchState(state, {
                    isLoading: false,
                    error: apiErrorKey(err, 'common.state.loadError'),
                  });
                },
              }),
            );
        }),
      ),
    ),

    changePage(pageNumber: number, pageSize: number) {
      this.loadOrders({
        pageNumber,
        pageSize
      });
    }
  }))
)
