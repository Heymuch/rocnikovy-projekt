import { inject } from '@angular/core';
import { pipe, switchMap, tap } from 'rxjs';
import { OrderOverview, OrderOverviewResponseDTO } from 'src/app/order/order';
import { patchState, signalStore, withMethods, withState } from '@ngrx/signals';
import { ApiIncludes, OrderPageRequest, OrdersService } from 'src/app/order/order.service';
import { transformOrdersResponse } from 'src/app/order/order.transformer';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { tapResponse } from '@ngrx/operators';
import { AuthService } from 'src/app/commons/auth/auth.service';
import { withPagination } from 'src/app/commons/store/with-pagination.feature';

interface OrdersOverviewState {
  orders: OrderOverview[];
}

const initialState: OrdersOverviewState = {
  orders: [],
};

export const OrdersOverviewStore = signalStore(
  { providedIn: 'root' },
  withState(initialState),
  withPagination(),
  withMethods((store, ordersService = inject(OrdersService), authService = inject(AuthService)) => {

    const loadOrders = rxMethod<OrderPageRequest>(
      pipe(
        tap((request) => store._startLoading(request)),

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
                  patchState(store, { orders: transformOrdersResponse(response) });
                  store._setLoaded(response);
                },

                error: (err: HttpErrorResponse | Error) => {
                  console.error('Chyba při načítání objednávek:', err);

                  patchState(store, { orders: [] });
                  store._setFailed(err);
                },
              }),
            );
        }),
      ),
    );

    return {
      loadOrders,

      changePage(pageNumber: number, pageSize: number): void {
        loadOrders({ pageNumber, pageSize });
      },

      /** Znovu načte aktuální stránku (např. po chybě). */
      reload(): void {
        loadOrders({ pageNumber: store.page(), pageSize: store.size() });
      },
    };
  })
)
