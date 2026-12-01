import { ChangeDetectionStrategy, Component } from '@angular/core';
import { MatIcon } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';

@Component({
  selector: 'app-home',
  imports: [MatIcon, TranslatePipe],
  templateUrl: './home.html',
  styleUrl: './home.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Home {
  protected readonly features = [
    { key: 'routeOptimization', icon: 'map' },
    { key: 'smartGrouping', icon: 'train' },
    { key: 'clearSystem', icon: 'dashboard' },
  ] as const;
}
