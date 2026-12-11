import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatIcon } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';

import { OrderStatusHistoryDTO } from 'src/app/order/order';
import { DaytimeDisplayPipe } from 'src/app/commons/daytime-display.pipe';
import { StatusChip } from 'src/app/commons/ui/status-chip/status-chip';

@Component({
  selector: 'app-order-status-history',
  imports: [MatIcon, TranslatePipe, DaytimeDisplayPipe, StatusChip],
  templateUrl: './order-status-history.html',
  styleUrl: './order-status-history.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OrderStatusHistory {
  readonly history = input.required<OrderStatusHistoryDTO[]>();
}
