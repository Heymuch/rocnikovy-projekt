import { inject } from '@angular/core';
import { exhaustMap, pipe, switchMap, tap } from 'rxjs';
import { patchState, signalStore, withMethods, withState } from '@ngrx/signals';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { tapResponse } from '@ngrx/operators';
import { MatSnackBar } from '@angular/material/snack-bar';
import { TranslateService } from '@ngx-translate/core';

import {
  AssembleTrainSetsResponseDTO,
  TrainSetOverview,
  TrainSetOverviewResponseDTO,
} from 'src/app/train-set/train-set';

import { TrainSetPageRequest, TrainSetsService } from 'src/app/train-set/train-set.service';

import { transformTrainSetsResponse } from 'src/app/train-set/train-set.transformer';
import { apiErrorKey, globalApiErrorKey } from 'src/app/commons/error/api-error';
import { withPagination } from 'src/app/commons/store/with-pagination.feature';

const MAX_CODES_IN_MESSAGE = 3;

interface TrainsOverviewState {
  trains: TrainSetOverview[];
  isAssembling: boolean;
}

const initialState: TrainsOverviewState = {
  trains: [],
  isAssembling: false,
};

export const TrainsOverviewStore = signalStore(
  { providedIn: 'root' },
  withState(initialState),
  withPagination(),
  withMethods(
    (
      store,
      trainSetsService = inject(TrainSetsService),
      snackBar = inject(MatSnackBar),
      translate = inject(TranslateService),
    ) => {
      const loadTrains = rxMethod<TrainSetPageRequest>(
        pipe(
          tap((request) => store._startLoading(request)),

          switchMap((request) =>
            trainSetsService.searchTrainSets(request).pipe(
              tapResponse({
                next: (response: TrainSetOverviewResponseDTO) => {
                  patchState(store, { trains: transformTrainSetsResponse(response) });
                  store._setLoaded(response);
                },

                error: (err: HttpErrorResponse | Error) => {
                  console.error('Chyba při načítání vlaků:', err);

                  patchState(store, { trains: [] });
                  store._setFailed(err);
                },
              }),
            ),
          ),
        ),
      );

      const showMessage = (message: string, duration: number): void => {
        snackBar.open(message, translate.instant('train.overview.assemble.close'), { duration });
      };

      const buildSummary = (result: AssembleTrainSetsResponseDTO): string => {
        if (result.createdTrainSetsCount === 0) {
          return translate.instant('train.overview.assemble.nothing');
        }

        const codes = result.createdTrainSetCodes;
        const shownCodes =
          codes.slice(0, MAX_CODES_IN_MESSAGE).join(', ') +
          (codes.length > MAX_CODES_IN_MESSAGE ? ', …' : '');

        return translate.instant('train.overview.assemble.success', {
          trains: result.createdTrainSetsCount,
          orders: result.assignedOrdersCount,
          codes: shownCodes,
        });
      };

      const assembleTrains = rxMethod<void>(
        pipe(
          exhaustMap(() => {
            patchState(store, { isAssembling: true });

            return trainSetsService.assembleTrainSets().pipe(
              tapResponse({
                next: (result: AssembleTrainSetsResponseDTO) => {
                  patchState(store, { isAssembling: false });
                  showMessage(buildSummary(result), 8000);

                  loadTrains({
                    pageNumber: 0,
                    pageSize: store.size(),
                  });
                },

                error: (err: HttpErrorResponse | Error) => {
                  console.error('Failed to assemble train sets', err);
                  patchState(store, { isAssembling: false });

                  if (globalApiErrorKey(err)) return;

                  showMessage(
                    translate.instant(
                      apiErrorKey(err, 'train.overview.assemble.failed', {
                        403: 'train.overview.assemble.forbidden',
                      }),
                    ),
                    5000,
                  );
                },
              }),
            );
          }),
        ),
      );

      return {
        loadTrains,
        assembleTrains,

        changePage(pageNumber: number, pageSize: number): void {
          loadTrains({
            pageNumber,
            pageSize,
          });
        },

        reload(): void {
          loadTrains({
            pageNumber: store.page(),
            pageSize: store.size(),
          });
        },
      };
    },
  ),
);
