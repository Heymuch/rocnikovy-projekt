import { Component, input, ChangeDetectionStrategy, computed } from '@angular/core';

import {
  MatCell,
  MatCellDef,
  MatColumnDef,
  MatHeaderCell,
  MatHeaderCellDef,
  MatHeaderRow,
  MatHeaderRowDef,
  MatNoDataRow,
  MatRow,
  MatRowDef,
  MatTable,
} from '@angular/material/table';
import { TranslatePipe } from '@ngx-translate/core';
import { DaytimeDisplayPipe } from 'src/app/commons/daytime-display.pipe';
import { StatusChip } from 'src/app/commons/ui/status-chip/status-chip';
import { OrderOverview } from 'src/app/order/order';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-orders-table',
  imports: [
    MatTable,
    MatColumnDef,
    MatHeaderCell,
    MatCell,
    MatHeaderRow,
    MatRow,
    MatHeaderCellDef,
    MatCellDef,
    MatHeaderRowDef,
    MatRowDef,
    MatNoDataRow,
    TranslatePipe,
    DaytimeDisplayPipe,
    StatusChip,
    RouterLink,
  ],
  templateUrl: './orders-table.html',
  styleUrl: './orders-table.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OrdersTable {
  readonly orders = input.required<OrderOverview[]>();
  readonly showUser = input<boolean>(false);
  readonly displayedColumns = computed<string[]>(() => [
    'code',
    'name',
    'status',
    ...(this.showUser() ? ['user'] : []),
    'cargoType',
    'route',
    'departure',
    'arrival',
  ]);
}
