import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatButton } from '@angular/material/button';
import { TranslatePipe } from '@ngx-translate/core';
import { EditOrderStore } from './edit-order.store';
import { StateMessage } from 'src/app/commons/ui/state-message/state-message';
import { OrderCreateRequestDTO } from 'src/app/order/order';
import { OrderForm, OrderFormCalculation } from 'src/app/order/order-form/order-form';
import { OrderSummary } from 'src/app/order/order-summary/order-summary';

@Component({
  selector: 'app-edit-order',
  imports: [
    StateMessage,
    OrderForm,
    MatCardModule,
    MatIconModule,
    MatButton,
    TranslatePipe,
    OrderSummary
  ],
  providers: [
    EditOrderStore
  ],
  templateUrl: './edit-order.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  styleUrl: './edit-order.scss',
})
export class EditOrder implements OnInit {
  readonly store = inject(EditOrderStore);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private orderId = '';
  protected readonly pendingOrder = signal<OrderCreateRequestDTO | null>(null);
  protected readonly stationFromName = signal('');
  protected readonly stationToName = signal('');

  ngOnInit(): void {
    this.orderId = this.route.snapshot.paramMap.get('id') ?? '';
    if (this.orderId) {
      this.store.loadOrder(this.orderId);
    }
  }

  protected calculate(event: OrderFormCalculation): void {
    this.pendingOrder.set(event.order);
    this.stationFromName.set(event.stationFromName);
    this.stationToName.set(event.stationToName);
    this.store.calculateOrder(event.request);
  }

  protected submitOrder(): void {
    const order = this.pendingOrder();
    if (order && !this.store.isSubmitting()) {
      this.store.updateOrder({
        id: this.orderId,
        payload: order
      });
    }
  }

  protected cancel(): void {
    void this.router.navigate([ '/order-overview', this.orderId]);
  }
}
