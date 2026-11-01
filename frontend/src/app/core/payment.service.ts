import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

export interface CreateOrderResponse {
  orderId: string;
  status: string;
  paymentUrl: string;
}

export interface OrderStatusResponse {
  id: string;
  courseId: string;
  amount: number;
  status: string;
  createdAt: string;
  updatedAt: string;
}

@Injectable({ providedIn: 'root' })
export class PaymentService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = environment.apiGatewayUrl;

  private authHeaders(): HttpHeaders {
    const token = localStorage.getItem('accessToken');
    return new HttpHeaders(token ? { Authorization: `Bearer ${token}` } : {});
  }

  createOrder(courseId: string): Observable<CreateOrderResponse> {
    return this.http.post<CreateOrderResponse>(
      `${this.apiUrl}/api/v1/payments/orders`,
      { courseId },
      { headers: this.authHeaders() }
    );
  }

  getOrder(orderId: string): Observable<OrderStatusResponse> {
    return this.http.get<OrderStatusResponse>(
      `${this.apiUrl}/api/v1/payments/orders/${orderId}`,
      { headers: this.authHeaders() }
    );
  }
}
