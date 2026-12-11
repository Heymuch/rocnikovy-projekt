import { inject } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { exhaustMap, filter, pipe, tap } from 'rxjs';
import { patchState, signalStore, withMethods, withState } from '@ngrx/signals';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { tapResponse } from '@ngrx/operators';

import { CargoTypeDTO } from 'src/app/cargo/cargo';
import { CargoTypeService } from 'src/app/cargo/cargo-type-service';

interface CargoTypesState {
  cargoTypes: CargoTypeDTO[];
  isLoading: boolean;
  error: boolean;
}

const initialState: CargoTypesState = {
  cargoTypes: [],
  isLoading: false,
  error: false,
};

/**
 * Číselník typů zboží. Je pro všechny formuláře stejný, proto je store
 * v rootu a seznam se ze serveru stáhne jen jednou (další `load()` už nic nedělá).
 * Po chybě se při dalším `load()` zkusí načtení znovu.
 */
export const CargoTypesStore = signalStore(
  { providedIn: 'root' },
  withState(initialState),

  withMethods((state, cargoTypeService = inject(CargoTypeService)) => ({
    load: rxMethod<void>(
      pipe(
        filter(() => state.cargoTypes().length === 0),
        tap(() => patchState(state, { isLoading: true, error: false })),

        exhaustMap(() =>
          cargoTypeService.getAll().pipe(
            tapResponse({
              next: (cargoTypes: CargoTypeDTO[]) => {
                patchState(state, { cargoTypes, isLoading: false });
              },

              error: (err: HttpErrorResponse | Error) => {
                console.error('Chyba při načítání typů zboží:', err);

                patchState(state, { isLoading: false, error: true });
              },
            }),
          ),
        ),
      ),
    ),
  })),
);
