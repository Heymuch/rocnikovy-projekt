import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** Barevná varianta štítku = hodnota stavu z backendu (OrderStatus) nebo stav vlaku. */
export type StatusTone =
  | 'IN_QUEUE'
  | 'CONFIRMED'
  | 'IN_TRANSIT'
  | 'DELIVERED'
  | 'EXPIRED'
  | 'CANCELLED'
  | 'UPCOMING'
  | 'DEPARTED';

/**
 * Barevný štítek stavu. Text se předává přes content projection:
 * <app-status-chip [tone]="order.status">{{ 'order.status.' + order.status | translate }}</app-status-chip>
 */
@Component({
  selector: 'app-status-chip',
  template: '<ng-content />',
  styleUrl: './status-chip.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '[attr.data-tone]': 'tone()',
  },
})
export class StatusChip {
  readonly tone = input.required<StatusTone>();
}
