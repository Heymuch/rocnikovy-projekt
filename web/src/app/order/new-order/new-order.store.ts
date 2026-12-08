import { inject } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';
import { exhaustMap, pipe, tap } from 'rxjs';
import { patchState, signalStore, withMethods, withState } from '@ngrx/signals';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { tapResponse } from '@ngrx/operators';

import {
  OrderCreateRequestDTO,
  OrderCreateResponseDTO,
} from 'src/app/order/order';
import { OrdersService } from 'src/app/order/order.service';
import { withOrderCalculation } from 'src/app/order/order-calculation.feature';
import { apiErrorKey } from 'src/app/commons/error/api-error';

export const NewOrderStore = signalStore(
  withOrderCalculation(),
  withState({
    isSubmitting: false,
  }),

  withMethods(
    (
      state,
      ordersService = inject(OrdersService),
      router = inject(Router),
    ) => ({
      createOrder: rxMethod<OrderCreateRequestDTO>(
        pipe(
          tap(() =>
            patchState(state, {
              isSubmitting: true,
              error: null,
            }),
          ),

          exhaustMap((request) =>
            ordersService.createOrder(request).pipe(
              tapResponse({
                next: (response: OrderCreateResponseDTO) => {
                  patchState(state, {
                    isSubmitting: false,
                  });

                  void router.navigate(['/order-overview', response.order.id]);
                },

                error: (err: HttpErrorResponse | Error) => {
                  console.error('Chyba při vytváření objednávky:', err);

                  patchState(state, {
                    isSubmitting: false,
                    error: apiErrorKey(err, 'order.form.createError', {
                      400: 'order.form.invalidRequest',
                      403: 'order.form.createForbidden',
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
