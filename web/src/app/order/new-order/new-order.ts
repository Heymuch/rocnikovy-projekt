import {
  ChangeDetectionStrategy,
  Component,
  inject, signal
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
import { RouteHeader } from 'src/app/commons/ui/route-header/route-header';
import { DaytimeDisplayPipe } from 'src/app/commons/daytime-display.pipe';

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
    RouteMap,
    RouteHeader,
    DaytimeDisplayPipe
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
  protected readonly pendingOrder = signal<OrderCreateRequestDTO | null>(null);
  protected readonly stationFromName = signal('');
  protected readonly stationToName = signal('');

  protected calculate(event: OrderFormCalculation): void {
    this.pendingOrder.set(event.order);
    this.stationFromName.set(event.stationFromName);
    this.stationToName.set(event.stationToName);
    this.store.calculateOrder(event.request);
  }

  protected submitOrder(): void {
    const order = this.pendingOrder();
    if (order && !this.store.isSubmitting()) {
      this.store.createOrder(order);
    }
  }

  protected cancel(): void {
    void this.router.navigate(['/my-orders']);
  }
}
