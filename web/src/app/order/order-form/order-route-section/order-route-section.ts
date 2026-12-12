import { ChangeDetectionStrategy, Component, input, model } from '@angular/core';
import { FormControl } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';

import { refreshOnControlEvents } from 'src/app/commons/form/refresh-on-control-events';
import { StationDTO } from 'src/app/station/station';
import { StationCombobox } from 'src/app/station/station-combobox/station-combobox';

/** Karta formuláře objednávky: výchozí a cílová stanice. */
@Component({
  selector: 'app-order-route-section',
  imports: [
    MatCardModule,
    MatIconModule,
    TranslatePipe,
    StationCombobox,
  ],
  templateUrl: './order-route-section.html',
  styleUrl: './order-route-section.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  // Karta se v mřížce formuláře chová jako přímý potomek.
  host: { style: 'display: contents' },
})
export class OrderRouteSection {
  readonly stationFrom = input.required<FormControl<string | null>>();
  readonly stationTo = input.required<FormControl<string | null>>();

  readonly selectedStationFrom = model<StationDTO | null>(null);
  readonly selectedStationTo = model<StationDTO | null>(null);

  /** Formulář má stejnou výchozí a cílovou stanici. */
  readonly sameStations = input(false);

  constructor() {
    refreshOnControlEvents(() => [this.stationFrom(), this.stationTo()]);
  }
}
