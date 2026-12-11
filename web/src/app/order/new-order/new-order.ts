import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { LanguageService } from 'src/app/commons/i18n/language.service';
import { NewOrderStore } from './new-order.store';
import { OrderCreateRequestDTO } from 'src/app/order/order';
import { OrderForm, OrderFormCalculation } from 'src/app/order/order-form/order-form';
import { OrderSummary } from 'src/app/order/order-summary/order-summary';

@Component({
  selector: 'app-new-order',
  imports: [
    OrderForm,
    MatCardModule,
    MatIconModule,
    TranslatePipe,
    OrderSummary
  ],
  providers: [NewOrderStore],
  templateUrl: './new-order.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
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
    void this.router.navigate(['/order-overview']);
  }
}
