import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { map, Observable } from 'rxjs';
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
  status: 'PENDING' | 'PAID' | 'ENROLLED' | 'CANCELLED';
  createdAt: string;
  updatedAt: string;
}

interface ApiResponse<T> {
  code: number;
  message?: string;
  data: T;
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
    return this.http.post<ApiResponse<CreateOrderResponse>>(
      `${this.apiUrl}/api/v1/payments/orders`,
      { courseId },
      { headers: this.authHeaders() }
    ).pipe(map(response => response.data));
  }

  getOrder(orderId: string): Observable<OrderStatusResponse> {
    return this.http.get<ApiResponse<OrderStatusResponse>>(
      `${this.apiUrl}/api/v1/payments/orders/${orderId}`,
      { headers: this.authHeaders() }
    ).pipe(map(response => response.data));
  }
}
