import {
  ChangeDetectionStrategy,
  Component,
  inject,
  OnInit
} from '@angular/core';

import { CurrencyPipe, DecimalPipe } from '@angular/common';

import {
  ActivatedRoute,
  Router
} from '@angular/router';

import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatButton } from '@angular/material/button';
import { TranslatePipe } from '@ngx-translate/core';

import { RouteMap } from 'src/app/commons/route-map/route-map';
import { LanguageService } from 'src/app/commons/i18n/language.service';

import { NewOrderStore } from 'src/app/order/new-order/new-order.store';

import { EditOrderStore } from './edit-order.store';

import { StateMessage } from 'src/app/commons/ui/state-message/state-message';

import { OrderCreateRequestDTO } from 'src/app/order/order';

import {
  OrderForm,
  OrderFormCalculation
} from 'src/app/order/order-form/order-form';

@Component({
  selector: 'app-edit-order',
  imports: [
    StateMessage,
    OrderForm,
    CurrencyPipe,
    DecimalPipe,
    MatCardModule,
    MatIconModule,
    MatButton,
    TranslatePipe,
    RouteMap
  ],
  providers: [
    NewOrderStore,
    EditOrderStore
  ],
  templateUrl: './edit-order.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  styleUrl: './edit-order.scss',
})
export class EditOrder implements OnInit {

  readonly orderStore = inject(EditOrderStore);

  readonly store = inject(NewOrderStore);

  protected readonly language = inject(LanguageService);

  private readonly route = inject(ActivatedRoute);

  private readonly router = inject(Router);

  private orderId = '';

  protected pendingOrder: OrderCreateRequestDTO | null = null;

  protected stationFromName = '';

  protected stationToName = '';

  ngOnInit(): void {

    this.orderId =
      this.route.snapshot.paramMap.get('id') ?? '';

    if (this.orderId) {
      this.orderStore.loadOrder(this.orderId);
    }
  }

  protected calculate(event: OrderFormCalculation): void {

    this.pendingOrder = event.order;

    this.stationFromName = event.stationFromName;

    this.stationToName = event.stationToName;

    this.store.calculateOrder(event.request);
  }

  protected submitOrder(): void {

    if (this.pendingOrder && !this.orderStore.isSubmitting()) {

      this.orderStore.updateOrder({
        id: this.orderId,
        payload: this.pendingOrder
      });
    }
  }

  protected cancel(): void {

    void this.router.navigate([
      '/my-orders',
      this.orderId
    ]);
  }
}
