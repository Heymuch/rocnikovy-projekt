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

interface EditOrderState {
  order: OrderDetail | null;
  isLoading: boolean;
  loadError: boolean;
  isSubmitting: boolean;
}

const initialState: EditOrderState = {
  order: null,
  isLoading: false,
  loadError: false,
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
              loadError: false,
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
                    loadError: order.status !== OrderStatus.IN_QUEUE,
                  });
                },

                error: (error: HttpErrorResponse | Error) => {
                  console.error('Chyba při načítání objednávky:', error);

                  patchState(state, {
                    isLoading: false,
                    loadError: true,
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
                    error: 'order.form.updateError',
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
