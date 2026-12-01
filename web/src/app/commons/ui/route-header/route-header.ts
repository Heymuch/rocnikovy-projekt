import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatIcon } from '@angular/material/icon';

/** Řádek „Odkud → Kam“ v hlavičce karty. */
@Component({
  selector: 'app-route-header',
  imports: [MatIcon],
  template: `
    <span class="station">{{ from() ?? '—' }}</span>
    <mat-icon aria-hidden="true">arrow_right_alt</mat-icon>
    <span class="station station--end">{{ to() ?? '—' }}</span>
  `,
  styleUrl: './route-header.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RouteHeader {
  readonly from = input<string | null | undefined>();
  readonly to = input<string | null | undefined>();
}
