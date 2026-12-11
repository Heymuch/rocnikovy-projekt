import {
  Component,
  inject,
  OnInit,
  ChangeDetectionStrategy
} from '@angular/core';

import { TranslatePipe } from '@ngx-translate/core';

import { TrainTable } from 'src/app/train-set/train-table/train-table';
import { TrainsOverviewStore } from 'src/app/train-set/trains-overview.store';

import {
  MatPaginatorModule,
  PageEvent
} from '@angular/material/paginator';
import { MatButtonModule } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { MatProgressSpinner } from '@angular/material/progress-spinner';

import { StateMessage } from 'src/app/commons/ui/state-message/state-message';
import { PaginatedTableDirective } from 'src/app/commons/directives/paginated-table.directive';

@Component({
  selector: 'app-train-overview',
  imports: [
    TrainTable,
    TranslatePipe,
    MatPaginatorModule,
    MatButtonModule,
    MatIcon,
    MatProgressSpinner,
    PaginatedTableDirective,
    StateMessage,
  ],
  templateUrl: './train-overview.html',
  styleUrl: './train-overview.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TrainOverview implements OnInit {

  readonly store = inject(TrainsOverviewStore);
  readonly trains = this.store.trains;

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
