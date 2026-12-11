import { Component, inject, input, ChangeDetectionStrategy, computed } from '@angular/core';
import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { Router, RouterLink } from '@angular/router';

import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { MatCardModule } from '@angular/material/card';

import { OrderStatus } from 'src/app/order/order-status/order-status';
import { DaytimeDisplayPipe } from 'src/app/commons/daytime-display.pipe';
import {TranslatePipe, TranslateService} from '@ngx-translate/core';

import { OrderDetailStore } from 'src/app/order/order-detail/order-detail.store';
import {RouteMap} from 'src/app/commons/route-map/route-map';
import { OrderStatusHistory } from 'src/app/order/order-status-history/order-status-history';
import { LanguageService } from 'src/app/commons/i18n/language.service';
import { DetailToolbar } from 'src/app/commons/ui/detail-toolbar/detail-toolbar';
import { RouteHeader } from 'src/app/commons/ui/route-header/route-header';
import { StateMessage } from 'src/app/commons/ui/state-message/state-message';
import { StatusChip } from 'src/app/commons/ui/status-chip/status-chip';
import { AuthService } from 'src/app/commons/auth/auth.service';

@Component({
  selector: 'app-order-detail',
  standalone: true,
  imports: [
    MatButton,
    MatIcon,
    MatCardModule,
    CurrencyPipe,
    DecimalPipe,
    DaytimeDisplayPipe,
    TranslatePipe,
    RouterLink,
    RouteMap,
    OrderStatusHistory,
    DetailToolbar,
    RouteHeader,
    StateMessage,
    StatusChip,
  ],
  providers: [OrderDetailStore],
  templateUrl: './order-detail.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './order-detail.scss',
})
export class OrderDetail {
  private readonly router = inject(Router);

  /** ID objednávky z URL (`/order-overview/:id`), předává ho router. */
  readonly id = input.required<string>();

  readonly store = inject(OrderDetailStore);
  readonly auth = inject(AuthService);
  private readonly translate = inject(TranslateService);
  readonly order = this.store.order;
  protected readonly language = inject(LanguageService);
  protected readonly OrderStatus = OrderStatus;

  readonly showTransportDetails = computed(() => {
    const status = this.order()?.status;

    return status === OrderStatus.CONFIRMED ||
      status === OrderStatus.IN_TRANSIT ||
      status === OrderStatus.DELIVERED;
  });

  constructor() {
    // Při změně ID v URL se detail načte znovu.
    this.store.loadOrder(
      computed(() => ({
        id: this.id(),
        isAdmin: this.auth.isAdmin(),
      }))
    );
  }

  /** Návrat na přehled objednávek (funguje i po otevření detailu v novém panelu). */
  goBack(): void {
    void this.router.navigate(['/order-overview']);
  }

  cancelOrder(): void {
    const order = this.order();

    if (
      !order ||
      order.status !== OrderStatus.IN_QUEUE ||
      this.store.isCancelling()
    ) {
      return;
    }

    const confirmed = window.confirm(
      this.translate.instant('order.cancel.confirm')
    );

    if (confirmed) {
      this.store.cancelOrder(order.id);
    }
  }
}
