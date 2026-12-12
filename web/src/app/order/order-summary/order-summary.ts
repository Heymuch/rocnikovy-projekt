import { ChangeDetectionStrategy, Component, inject, input, output } from '@angular/core';
import { LanguageService } from 'src/app/commons/i18n/language.service';
import { OrderCalculation, OrderCreateRequestDTO } from 'src/app/order/order';
import { MatCard, MatCardContent, MatCardHeader, MatCardTitle } from '@angular/material/card';
import { MatIcon } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { DaytimeDisplayPipe } from 'src/app/commons/daytime-display.pipe';
import { RouteMap } from 'src/app/commons/route-map/route-map';
import { MatButton } from '@angular/material/button';
import { RouteHeader } from 'src/app/commons/ui/route-header/route-header';

@Component({
  imports: [
    MatCard,
    MatCardContent,
    MatIcon,
    MatCardTitle,
    MatCardHeader,
    TranslatePipe,
    DecimalPipe,
    DaytimeDisplayPipe,
    CurrencyPipe,
    RouteMap,
    MatButton,
    RouteHeader,
  ],
  selector: 'app-order-summary',
  styleUrl: './order-summary.scss',
  templateUrl: './order-summary.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OrderSummary {
  protected readonly language = inject(LanguageService);

  readonly calculation = input.required<OrderCalculation>();
  readonly order = input.required<OrderCreateRequestDTO>();
  readonly stationFromName = input.required<string>();
  readonly stationToName = input.required<string>();
  readonly isSubmitting = input(false);
  readonly error = input<string | null>(null);
  readonly submitLabel = input('order.form.submit');

  readonly back = output<void>();
  readonly confirm = output<void>();
}
