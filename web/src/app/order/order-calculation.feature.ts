import { inject } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { pipe, switchMap, tap } from 'rxjs';
import {
  patchState,
  signalStoreFeature,
  withMethods,
  withState,
} from '@ngrx/signals';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { tapResponse } from '@ngrx/operators';

import {
  OrderCalculateRequestDTO,
  OrderCalculateResponseDTO,
  OrderCalculation,
} from 'src/app/order/order';
import { OrdersService } from 'src/app/order/order.service';
import { transformOrderCalculationResponse } from 'src/app/order/order.transformer';
import { apiErrorKey } from 'src/app/commons/error/api-error';

export type OrderFormStep = 'form' | 'summary';

export interface OrderCalculationState {
  step: OrderFormStep;
  calculation: OrderCalculation | null;
  isCalculating: boolean;
  error: string | null;
}

const initialCalculationState: OrderCalculationState = {
  step: 'form',
  calculation: null,
  isCalculating: false,
  error: null,
};

export function withOrderCalculation() {
  return signalStoreFeature(
    withState<OrderCalculationState>(initialCalculationState),

    withMethods((state, ordersService = inject(OrdersService)) => ({
      calculateOrder: rxMethod<OrderCalculateRequestDTO>(
        pipe(
          tap(() =>
            patchState(state, {
              isCalculating: true,
              error: null,
            }),
          ),

          switchMap((request) =>
            ordersService.calculateOrder(request).pipe(
              tapResponse({
                next: (response: OrderCalculateResponseDTO) => {
                  const calculation = transformOrderCalculationResponse(response);

                  patchState(state, {
                    calculation,
                    step: 'summary',
                    isCalculating: false,
                  });
                },

                error: (err: HttpErrorResponse | Error) => {
                  console.error('Chyba při výpočtu objednávky:', err);

                  patchState(state, {
                    isCalculating: false,
                    // 400 = např. mezi stanicemi nevede trasa
                    error: apiErrorKey(err, 'order.form.calculateError', {
                      400: 'order.form.invalidRequest',
                    }),
                  });
                },
              }),
            ),
          ),
        ),
      ),

      backToForm(): void {
        patchState(state, {
          step: 'form',
          error: null,
        });
      },

      resetCalculation(): void {
        patchState(state, initialCalculationState);
      },
    })),
  );
}
