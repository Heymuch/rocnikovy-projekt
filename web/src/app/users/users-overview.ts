import { DecimalPipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  inject,
  OnInit
} from '@angular/core';

import { MatButtonModule } from '@angular/material/button';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatTableModule } from '@angular/material/table';

import { TranslatePipe } from '@ngx-translate/core';

import { DaytimeDisplayPipe } from 'src/app/commons/daytime-display.pipe';
import { PaginatedTableDirective } from 'src/app/commons/directives/paginated-table.directive';
import { StateMessage } from 'src/app/commons/ui/state-message/state-message';

import { UsersOverviewStore } from './users-overview.store';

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

  readonly store = inject(UsersOverviewStore);

  readonly columns = [
    'name',
    'email',
    'ordersCount',
    'totalSpent',
    'lastActivityAt',
    'status',
    'actions'
  ];

  ngOnInit(): void {
    this.store.reload();
  }

  onPageChange(event: PageEvent): void {
    this.store.changePage(
      event.pageIndex,
      event.pageSize
    );
  }
}
