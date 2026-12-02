import { inject } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';

import {
  patchState,
  signalStore,
  withMethods,
  withState
} from '@ngrx/signals';

import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { tapResponse } from '@ngrx/operators';

import {
  exhaustMap,
  pipe,
  switchMap,
  tap
} from 'rxjs';

import { OrdersService } from 'src/app/order/order.service';

import {
  OrderCreateRequestDTO,
  OrderDetailResponseDTO
} from 'src/app/order/order';

import { OrderStatus } from 'src/app/order/order-status/order-status';

import {
  transformOrderDetailResponse
} from 'src/app/order/order.transformer';

export const EditOrderStore = signalStore(

  withState({
    order: null as ReturnType<
      typeof transformOrderDetailResponse
    > | null,

    isLoading: false,
    loadError: false,
    isSubmitting: false,
    error: false
  }),

  withMethods((
    state,
    orders = inject(OrdersService),
    router = inject(Router)
  ) => ({

    loadOrder: rxMethod<string>(pipe(

      tap(() => patchState(state, {
        order: null,
        isLoading: true,
        loadError: false
      })),

      switchMap(id =>
        orders.getOrderDetail(id, [
          'cargoType',
          'station'
        ]).pipe(

          tapResponse({

            next: (response: OrderDetailResponseDTO) => {

              const order =
                transformOrderDetailResponse(response);

              patchState(state, {
                order,
                isLoading: false,
                loadError: order.status !== OrderStatus.IN_QUEUE
              });
            },

            error: (error: HttpErrorResponse | Error) => {

              console.error(
                'Chyba při načítání objednávky:',
                error
              );

              patchState(state, {
                isLoading: false,
                loadError: true
              });
            },
          })
        )
      ),
    )),

    updateOrder: rxMethod<{
      id: string;
      payload: OrderCreateRequestDTO;
    }>(pipe(

      tap(() => patchState(state, {
        isSubmitting: true,
        error: false
      })),

      exhaustMap(({ id, payload }) =>
        orders.updateOrder(id, payload).pipe(

          tapResponse({

            next: () => {

              patchState(state, {
                isSubmitting: false
              });

              void router.navigate(['/my-orders', id]);
            },

            error: (error: HttpErrorResponse | Error) => {

              console.error(
                'Chyba při úpravě objednávky:',
                error
              );

              patchState(state, {
                isSubmitting: false,
                error: true
              });
            },
          })
        )
      ),
    )),
  })),
);
