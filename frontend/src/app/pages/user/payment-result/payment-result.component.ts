import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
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

  orderId = '';
  callbackStatus = '';
  order: OrderStatusResponse | null = null;
  loading = true;

  ngOnInit(): void {
    this.route.queryParams.subscribe(params => {
      this.orderId = params['orderId'] || '';
      this.callbackStatus = params['status'] || '';
      if (this.orderId) {
        this.fetchOrderDetails();
      } else {
        this.loading = false;
      }
    });
  }

  fetchOrderDetails(): void {
    this.paymentService.getOrder(this.orderId).subscribe({
      next: res => {
        this.order = res;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
      }
    });
  }

  isSuccess(): boolean {
    return this.callbackStatus === 'SUCCESS' || this.order?.status === 'PAID';
  }

  formatPrice(price?: number): string {
    if (!price) return '0 ₫';
    return new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(price);
  }
}
