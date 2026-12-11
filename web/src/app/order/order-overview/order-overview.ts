import {
  Component,
  inject,
  OnInit,
  ChangeDetectionStrategy
} from '@angular/core';

import { OrdersTable } from 'src/app/order/orders-table/orders-table';
import { TranslatePipe } from '@ngx-translate/core';
import { OrdersOverviewStore } from 'src/app/order/order-overview/orders-overview.store';
import { MatButtonModule } from '@angular/material/button';
import {
  MatPaginatorModule,
  PageEvent
} from '@angular/material/paginator';
import { StateMessage } from 'src/app/commons/ui/state-message/state-message';
import { PaginatedTableDirective } from 'src/app/commons/directives/paginated-table.directive';
import { AuthService } from 'src/app/commons/auth/auth.service';

@Component({
  selector: 'app-order-overview',
  imports: [
    OrdersTable,
    TranslatePipe,
    MatButtonModule,
    MatPaginatorModule,
    PaginatedTableDirective,
    StateMessage,
  ],
  templateUrl: './order-overview.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OrderOverview implements OnInit {

  readonly store = inject(OrdersOverviewStore);
  readonly auth = inject(AuthService);
  readonly orders = this.store.orders;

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
