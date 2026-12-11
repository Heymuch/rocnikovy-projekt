import { Component, inject, input, ChangeDetectionStrategy } from '@angular/core';
import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { Router } from '@angular/router';
import { MatButton } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { DaytimeDisplayPipe } from 'src/app/commons/daytime-display.pipe';
import { TranslatePipe } from '@ngx-translate/core';

import { OrdersTable } from 'src/app/order/orders-table/orders-table';
import { TrainDetailStore } from 'src/app/train-set/train-detail.store';
import { TrainSetDetail } from 'src/app/train-set/train-set';
import { RouteMap } from 'src/app/commons/route-map/route-map';
import { getTrainStatus } from 'src/app/train-set/train-status';
import { LanguageService } from 'src/app/commons/i18n/language.service';
import { DetailToolbar } from 'src/app/commons/ui/detail-toolbar/detail-toolbar';
import { RouteHeader } from 'src/app/commons/ui/route-header/route-header';
import { StateMessage } from 'src/app/commons/ui/state-message/state-message';
import { StatusChip } from 'src/app/commons/ui/status-chip/status-chip';

@Component({
  selector: 'app-train-detail',
  standalone: true,
  imports: [
    MatButton,
    MatCardModule,
    CurrencyPipe,
    DecimalPipe,
    DaytimeDisplayPipe,
    TranslatePipe,
    OrdersTable,
    RouteMap,
    DetailToolbar,
    RouteHeader,
    StateMessage,
    StatusChip,
  ],
  providers: [TrainDetailStore],
  templateUrl: './train-detail.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './train-detail.scss',
})
export class TrainDetail {
  private readonly router = inject(Router);

  /** ID vlaku z URL (`/train-overview/:id`), předává ho router. */
  readonly id = input.required<string>();

  readonly store = inject(TrainDetailStore);
  readonly train = this.store.train;
  protected readonly language = inject(LanguageService);
  protected readonly trainStatus = getTrainStatus;

  constructor() {
    // Při změně ID v URL se detail načte znovu.
    this.store.loadTrain(this.id);
  }

  getLocomotiveNames(train: TrainSetDetail): string {
    return train.locomotives.map((locomotive) => locomotive.name).join(', ') || '—';
  }

  getWagonNames(train: TrainSetDetail): string {
    return train.wagons.map((wagon) => wagon.name).join(', ') || '—';
  }

  /** Návrat na přehled vlaků (funguje i po otevření detailu v novém panelu). */
  goBack(): void {
    void this.router.navigate(['/train-overview']);
  }
}
