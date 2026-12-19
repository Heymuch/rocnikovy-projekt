import { ChangeDetectionStrategy, Component, input } from '@angular/core';
export type StatusTone =
  | 'IN_QUEUE'
  | 'CONFIRMED'
  | 'IN_TRANSIT'
  | 'DELIVERED'
  | 'EXPIRED'
  | 'CANCELLED'
  | 'UPCOMING'
  | 'DEPARTED';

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
