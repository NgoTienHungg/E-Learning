import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { exhaustMap, Subscription, take, takeWhile, timer } from 'rxjs';
import { PaymentService, OrderStatusResponse } from '../../../core/payment.service';

@Component({
  selector: 'app-payment-result',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './payment-result.component.html',
  styleUrl: './payment-result.component.css'
})
export class PaymentResultComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly paymentService = inject(PaymentService);
  private readonly destroyRef = inject(DestroyRef);

  orderId = '';
  callbackStatus = '';
  order: OrderStatusResponse | null = null;
  loading = true;
  private orderPoll: Subscription | null = null;

  ngOnInit(): void {
    this.route.queryParams.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(params => {
      this.orderPoll?.unsubscribe();
      this.orderId = params['orderId'] || '';
      this.callbackStatus = params['status'] || '';
      this.order = null;
      if (this.orderId) {
        this.fetchOrderDetails();
      } else {
        this.loading = false;
      }
    });
  }

  fetchOrderDetails(): void {
    this.orderPoll?.unsubscribe();
    const orderId = this.orderId;
    this.loading = true;
    this.orderPoll = timer(0, 3000).pipe(
      exhaustMap(() => this.paymentService.getOrder(orderId)),
      take(21),
      takeWhile(order => order.status !== 'ENROLLED' && order.status !== 'CANCELLED', true),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({
      next: order => {
        this.order = order;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
      }
    });
  }

  isSuccess(): boolean {
    return this.order
      ? this.order.status === 'PAID' || this.order.status === 'ENROLLED'
      : this.callbackStatus === 'SUCCESS';
  }

  hasCourseAccess(): boolean {
    return this.order?.status === 'ENROLLED';
  }

  formatPrice(price?: number): string {
    if (!price) return '0 ₫';
    return new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(price);
  }
}
