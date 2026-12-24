import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { OrderHistoryItem, PaymentService } from '../../../core/payment.service';

@Component({
  selector: 'app-admin-purchase-history',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './admin-purchase-history.component.html',
  styleUrl: './admin-purchase-history.component.css'
})
export class AdminPurchaseHistoryComponent implements OnInit {
  private readonly paymentService = inject(PaymentService);

  orders: OrderHistoryItem[] = [];
  search = '';
  status = '';
  page = 0;
  readonly pageSize = 10;
  totalItems = 0;
  totalPages = 0;
  loading = false;
  retryingOrderId: string | null = null;
  retryMessage = '';
  retryMessageType: 'success' | 'error' = 'success';
  error = '';

  ngOnInit(): void {
    this.loadOrders();
  }

  loadOrders(): void {
    this.loading = true;
    this.error = '';
    this.paymentService.getAdminOrderHistory(this.page, this.pageSize, this.search, this.status).subscribe({
      next: result => {
        this.orders = result.items;
        this.totalItems = result.totalItems;
        this.totalPages = result.totalPages;
        this.loading = false;
      },
      error: () => {
        this.error = 'Không thể tải lịch sử đơn hàng. Vui lòng thử lại.';
        this.loading = false;
      }
    });
  }

  applyFilters(): void {
    this.page = 0;
    this.loadOrders();
  }

  changePage(page: number): void {
    if (page < 0 || page >= this.totalPages || page === this.page || this.loading) return;
    this.page = page;
    this.loadOrders();
  }

  retryEnrollment(order: OrderHistoryItem): void {
    if (this.retryingOrderId || order.status !== 'PAID') return;
    this.retryingOrderId = order.orderId;
    this.retryMessage = '';
    this.paymentService.retryAdminEnrollment(order.orderId).subscribe({
      next: () => {
        this.retryingOrderId = null;
        this.retryMessageType = 'success';
        this.retryMessage = `Đã cấp khóa học thành công cho đơn ${order.orderId}.`;
        this.loadOrders();
      },
      error: error => {
        this.retryingOrderId = null;
        this.retryMessageType = 'error';
        this.retryMessage = this.retryErrorMessage(error);
        this.loadOrders();
      }
    });
  }

  statusLabel(status: OrderHistoryItem['status']): string {
    switch (status) {
      case 'PENDING': return 'Chờ thanh toán';
      case 'PAID': return 'Đã thanh toán';
      case 'ENROLLED': return 'Đã cấp khóa học';
      case 'CANCELLED': return 'Đã hủy / thất bại';
    }
  }

  private retryErrorMessage(error: unknown): string {
    if (error instanceof HttpErrorResponse) {
      const message = error.error?.message ?? error.error?.detail;
      if (typeof message === 'string') return message;
      if (error.status === 409) return 'Đơn hàng đã được xử lý hoặc không còn chờ cấp khóa học.';
    }
    return 'Không thể cấp khóa học lúc này. Lỗi đã được ghi nhận và hệ thống sẽ tự động thử lại.';
  }
}
