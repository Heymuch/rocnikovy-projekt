import { inject } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';
import { exhaustMap, pipe, switchMap, tap } from 'rxjs';
import { patchState, signalStore, withMethods, withState } from '@ngrx/signals';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { tapResponse } from '@ngrx/operators';

import { OrdersService } from 'src/app/order/order.service';
import {
  OrderCreateRequestDTO,
  OrderDetail,
  OrderDetailResponseDTO,
} from 'src/app/order/order';
import { OrderStatus } from 'src/app/order/order-status/order-status';
import { transformOrderDetailResponse } from 'src/app/order/order.transformer';
import { withOrderCalculation } from 'src/app/order/order-calculation.feature';
import { apiErrorKey } from 'src/app/commons/error/api-error';

interface EditOrderState {
  order: OrderDetail | null;
  isLoading: boolean;
  /** Překladový klíč chyby načtení, `null` = bez chyby. */
  loadError: string | null;
  isSubmitting: boolean;
}

const initialState: EditOrderState = {
  order: null,
  isLoading: false,
  loadError: null,
  isSubmitting: false,
};

export const EditOrderStore = signalStore(
  withOrderCalculation(),
  withState(initialState),

  withMethods(
    (
      state,
      orders = inject(OrdersService),
      router = inject(Router),
    ) => ({
      loadOrder: rxMethod<string>(
        pipe(
          tap(() => {
            state.resetCalculation();
            patchState(state, {
              order: null,
              isLoading: true,
              loadError: null,
            });
          }),

          switchMap((id) =>
            orders.getOrderDetail(id, ['cargoType', 'station']).pipe(
              tapResponse({
                next: (response: OrderDetailResponseDTO) => {
                  const order = transformOrderDetailResponse(response);

                  patchState(state, {
                    order,
                    isLoading: false,
                    loadError: order.status !== OrderStatus.IN_QUEUE
                      ? 'order.errors.notEditable'
                      : null,
                  });
                },

                error: (error: HttpErrorResponse | Error) => {
                  console.error('Chyba při načítání objednávky:', error);

                  patchState(state, {
                    isLoading: false,
                    loadError: apiErrorKey(error, 'common.state.loadError', {
                      403: 'order.errors.forbidden',
                      404: 'order.errors.notFound',
                    }),
                  });
                },
              }),
            ),
          ),
        ),
      ),

      updateOrder: rxMethod<{
        id: string;
        payload: OrderCreateRequestDTO;
      }>(
        pipe(
          tap(() =>
            patchState(state, {
              isSubmitting: true,
              error: null,
            }),
          ),

          exhaustMap(({ id, payload }) =>
            orders.updateOrder(id, payload).pipe(
              tapResponse({
                next: () => {
                  patchState(state, {
                    isSubmitting: false,
                  });

                  void router.navigate(['/order-overview', id]);
                },

                error: (error: HttpErrorResponse | Error) => {
                  console.error('Chyba při úpravě objednávky:', error);

                  patchState(state, {
                    isSubmitting: false,
                    // 409 = objednávka mezitím přestala být ve frontě (byla potvrzena)
                    error: apiErrorKey(error, 'order.form.updateError', {
                      400: 'order.form.invalidRequest',
                      403: 'order.errors.forbidden',
                      404: 'order.errors.notFound',
                      409: 'order.form.conflict',
                    }),
                  });
                },
              }),
            ),
          ),
        ),
      ),
    }),
  ),
);
