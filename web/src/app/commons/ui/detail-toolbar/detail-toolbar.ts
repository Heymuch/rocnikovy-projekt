import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { MatIconButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';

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
