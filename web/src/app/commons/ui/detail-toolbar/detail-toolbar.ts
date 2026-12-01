import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { MatIconButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';

/**
 * Horní lišta detailu (objednávky, vlaku).
 *
 * <app-detail-toolbar [title]="order.code" (back)="goBack()">
 *   <app-status-chip ... />
 *   <ng-container toolbarActions> ...tlačítka... </ng-container>
 * </app-detail-toolbar>
 */
@Component({
  selector: 'app-detail-toolbar',
  imports: [MatIconButton, MatIcon, TranslatePipe],
  templateUrl: './detail-toolbar.html',
  styleUrl: './detail-toolbar.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DetailToolbar {
  readonly title = input.required<string>();
  readonly back = output<void>();
}
