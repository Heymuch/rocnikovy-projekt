import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatTableModule } from '@angular/material/table';
import { TranslatePipe } from '@ngx-translate/core';

import { TrainSetOverview } from 'src/app/train-set/train-set';
import { getTrainStatus } from 'src/app/train-set/train-status';
import { DaytimeDisplayPipe } from 'src/app/commons/daytime-display.pipe';
import { StatusChip } from 'src/app/commons/ui/status-chip/status-chip';

@Component({
  selector: 'app-train-table',
  imports: [MatTableModule, TranslatePipe, DaytimeDisplayPipe, RouterLink, StatusChip],
  templateUrl: './train-table.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TrainTable {
  readonly trains = input.required<TrainSetOverview[]>();

  readonly displayedColumns = [
    'code',
    'status',
    'route',
    'departureDate',
    'arrivalDate',
    'expirationDate',
  ];

  protected readonly trainStatus = getTrainStatus;
}
