import { DecimalPipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  OnInit,
  signal
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';

import { MatButtonModule } from '@angular/material/button';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';

import {
  TranslatePipe,
  TranslateService
} from '@ngx-translate/core';

import { DaytimeDisplayPipe } from 'src/app/commons/daytime-display.pipe';
import { PaginatedTableDirective } from 'src/app/commons/directives/paginated-table.directive';
import { StateMessage } from 'src/app/commons/ui/state-message/state-message';

import { UserOverview } from './users';
import { UsersService } from './users.service';

@Component({
  selector: 'app-users-overview',
  imports: [
    DecimalPipe,
    MatButtonModule,
    MatProgressSpinner,
    MatPaginatorModule,
    MatTableModule,
    TranslatePipe,
    DaytimeDisplayPipe,
    PaginatedTableDirective,
    StateMessage
  ],
  templateUrl: './users-overview.html',
  styleUrl: './users-overview.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class UsersOverview implements OnInit {

  private readonly service = inject(UsersService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly snackBar = inject(MatSnackBar);
  private readonly translate = inject(TranslateService);

  readonly users = signal<UserOverview[]>([]);

  readonly page = signal(0);
  readonly size = signal(25);
  readonly totalCount = signal(0);

  readonly isLoading = signal(false);
  readonly hasError = signal(false);

  readonly pendingIds = signal<ReadonlySet<string>>(new Set());

  readonly columns = [
    'name',
    'email',
    'ordersCount',
    'totalSpent',
    'lastActivityAt',
    'status',
    'actions'
  ];

  private requestVersion = 0;

  ngOnInit(): void {
    this.loadUsers();
  }

  loadUsers(): void {
    const version = ++this.requestVersion;

    this.isLoading.set(true);
    this.hasError.set(false);

    this.service.searchUsers(this.page(), this.size())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (response) => {
          if (version !== this.requestVersion) return;

          this.users.set(response.items);
          this.totalCount.set(response.totalCount);
          this.isLoading.set(false);
        },
        error: (error: HttpErrorResponse) => {
          if (version !== this.requestVersion) return;

          console.error('Failed to load users', error);
          this.hasError.set(true);
          this.isLoading.set(false);
        },
      });
  }

  onPageChange(event: PageEvent): void {
    this.page.set(event.pageIndex);
    this.size.set(event.pageSize);

    this.loadUsers();
  }

  toggleBlocked(user: UserOverview): void {
    if (this.pendingIds().has(user.id)) return;

    const desired = !user.isBlocked;

    this.pendingIds.update(
      ids => new Set([...ids, user.id])
    );

    this.service.setBlocked(user.id, desired)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.users.update(users => users.map(item =>
            item.id === user.id
              ? { ...item, isBlocked: desired }
              : item
          ));

          this.removePending(user.id);

          this.snackBar.open(
            this.translate.instant(
              desired
                ? 'users.messages.blocked'
                : 'users.messages.unblocked'
            ),
            undefined,
            { duration: 3500 }
          );
        },
        error: (error: HttpErrorResponse) => {
          console.error(
            'Failed to update user block state',
            error
          );

          this.removePending(user.id);

          this.snackBar.open(
            this.translate.instant(
              'users.messages.updateFailed'
            ),
            undefined,
            { duration: 5000 }
          );
        },
      });
  }

  private removePending(id: string): void {
    this.pendingIds.update(ids => {
      const next = new Set(ids);
      next.delete(id);
      return next;
    });
  }
}
