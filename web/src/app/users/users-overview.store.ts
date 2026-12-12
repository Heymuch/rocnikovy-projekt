import { inject } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { filter, mergeMap, pipe, switchMap, tap } from 'rxjs';
import { patchState, signalStore, withMethods, withState } from '@ngrx/signals';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { tapResponse } from '@ngrx/operators';
import { MatSnackBar } from '@angular/material/snack-bar';
import { TranslateService } from '@ngx-translate/core';

import { apiErrorKey, globalApiErrorKey } from 'src/app/commons/error/api-error';
import { PageRequest, withPagination } from 'src/app/commons/store/with-pagination.feature';

import { UserOverview, UsersSearchResponse } from './users';
import { UsersService } from './users.service';

interface UsersOverviewState {
  users: UserOverview[];
  /** Uživatelé, jejichž blokování právě probíhá. */
  pendingIds: string[];
}

const initialState: UsersOverviewState = {
  users: [],
  pendingIds: [],
};

export const UsersOverviewStore = signalStore(
  { providedIn: 'root' },
  withState(initialState),
  withPagination({ pageSize: 25 }),
  withMethods(
    (
      store,
      usersService = inject(UsersService),
      snackBar = inject(MatSnackBar),
      translate = inject(TranslateService),
    ) => {
      // `switchMap` zahodí odpověď staršího požadavku, takže stará data
      // nikdy nepřepíšou novější stránku.
      const loadUsers = rxMethod<PageRequest>(
        pipe(
          tap((request) => store._startLoading(request)),

          switchMap((request) =>
            usersService.searchUsers(request.pageNumber, request.pageSize).pipe(
              tapResponse({
                next: (response: UsersSearchResponse) => {
                  patchState(store, { users: response.items });
                  store._setLoaded(response);
                },

                error: (err: HttpErrorResponse | Error) => {
                  console.error('Failed to load users', err);

                  patchState(store, { users: [] });
                  store._setFailed(err);
                },
              }),
            ),
          ),
        ),
      );

      const addPending = (id: string): void =>
        patchState(store, { pendingIds: [...store.pendingIds(), id] });

      const removePending = (id: string): void =>
        patchState(store, { pendingIds: store.pendingIds().filter((item) => item !== id) });

      const showMessage = (message: string, duration: number): void => {
        snackBar.open(message, undefined, { duration });
      };

      // Různí uživatelé se mohou blokovat souběžně (`mergeMap`),
      // druhé kliknutí na stejného uživatele se ignoruje.
      const toggleBlocked = rxMethod<UserOverview>(
        pipe(
          filter((user) => !store.pendingIds().includes(user.id)),
          tap((user) => addPending(user.id)),

          mergeMap((user) => {
            const desired = !user.isBlocked;

            return usersService.setBlocked(user.id, desired).pipe(
              tapResponse({
                next: () => {
                  patchState(store, {
                    users: store
                      .users()
                      .map((item) =>
                        item.id === user.id ? { ...item, isBlocked: desired } : item,
                      ),
                  });

                  removePending(user.id);

                  showMessage(
                    translate.instant(
                      desired ? 'users.messages.blocked' : 'users.messages.unblocked',
                    ),
                    3500,
                  );
                },

                error: (err: HttpErrorResponse | Error) => {
                  console.error('Failed to update user block state', err);

                  removePending(user.id);

                  // 401, zablokovaný účet a 5xx už ohlásil apiErrorInterceptor.
                  if (globalApiErrorKey(err)) return;

                  showMessage(
                    translate.instant(
                      apiErrorKey(err, 'users.messages.updateFailed', {
                        400: 'users.messages.cannotBlockSelf',
                        404: 'users.messages.notFound',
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
        loadUsers,
        toggleBlocked,

        changePage(pageNumber: number, pageSize: number): void {
          loadUsers({ pageNumber, pageSize });
        },

        /** Znovu načte aktuální stránku (např. po chybě). */
        reload(): void {
          loadUsers({ pageNumber: store.page(), pageSize: store.size() });
        },
      };
    },
  ),
);
