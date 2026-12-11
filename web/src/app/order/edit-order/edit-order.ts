import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { Router } from '@angular/router';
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
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './edit-order.scss',
})
export class EditOrder {
  /** ID upravované objednávky z URL (`/order-overview/:id/edit`), předává ho router. */
  readonly id = input.required<string>();

  readonly store = inject(EditOrderStore);
  private readonly router = inject(Router);
  protected readonly pendingOrder = signal<OrderCreateRequestDTO | null>(null);
  protected readonly stationFromName = signal('');
  protected readonly stationToName = signal('');

  constructor() {
    // Při změně ID v URL se objednávka načte znovu.
    this.store.loadOrder(this.id);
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
        id: this.id(),
        payload: order
      });
    }
  }

  protected cancel(): void {
    void this.router.navigate(['/order-overview', this.id()]);
  }
}
