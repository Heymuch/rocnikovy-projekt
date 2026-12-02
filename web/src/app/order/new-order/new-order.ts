import {
  ChangeDetectionStrategy,
  Component,
  inject
} from '@angular/core';

import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { Router } from '@angular/router';

import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatButton } from '@angular/material/button';
import { TranslatePipe } from '@ngx-translate/core';

import { RouteMap } from 'src/app/commons/route-map/route-map';
import { LanguageService } from 'src/app/commons/i18n/language.service';

import { NewOrderStore } from './new-order.store';

import { OrderCreateRequestDTO } from 'src/app/order/order';

import {
  OrderForm,
  OrderFormCalculation
} from 'src/app/order/order-form/order-form';

@Component({
  selector: 'app-new-order',
  imports: [
    OrderForm,
    CurrencyPipe,
    DecimalPipe,
    MatCardModule,
    MatIconModule,
    MatButton,
    TranslatePipe,
    RouteMap
  ],
  providers: [NewOrderStore],
  templateUrl: './new-order.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  styleUrl: './new-order.scss',
})
export class NewOrder {

  readonly store = inject(NewOrderStore);

  protected readonly language = inject(LanguageService);

  private readonly router = inject(Router);

  protected pendingOrder: OrderCreateRequestDTO | null = null;

  protected stationFromName = '';

  protected stationToName = '';

  protected calculate(event: OrderFormCalculation): void {

    this.pendingOrder = event.order;

    this.stationFromName = event.stationFromName;

    this.stationToName = event.stationToName;

    this.store.calculateOrder(event.request);
  }

  protected submitOrder(): void {

    if (this.pendingOrder && !this.store.isSubmitting()) {
      this.store.createOrder(this.pendingOrder);
    }
  }

  protected cancel(): void {
    void this.router.navigate(['/my-orders']);
  }
}
