import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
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

export interface OrderHistoryItem {
  orderId: string;
  studentName: string;
  studentId: string;
  studentEmail: string | null;
  courseId: string;
  courseTitle: string;
  amount: number;
  status: 'PENDING' | 'PAID' | 'ENROLLED' | 'CANCELLED';
  enrollmentRetryCount: number;
  enrollmentLastError: string | null;
  enrollmentLastAttemptAt: string | null;
  enrollmentNextRetryAt: string | null;
  enrollmentNeedsAttention: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface PagedResult<T> {
  items: T[];
  currentPage: number;
  pageSize: number;
  totalItems: number;
  totalPages: number;
}

export interface TeacherRevenueItem {
  teacherId: string;
  teacherName: string;
  teacherEmail: string;
  revenue: number;
  paidOrders: number;
}

export interface CourseRevenueItem {
  courseId: string;
  courseTitle: string;
  revenue: number;
  paidOrders: number;
}

export interface RevenueReport<T> extends PagedResult<T> {
  totalRevenue: number;
  paidOrders: number;
}

interface ApiResponse<T> {
  code: number;
  message?: string;
  data: T;
  metadata?: {
    currentPage: number;
    pageSize: number;
    totalItems: number;
    totalPages: number;
  };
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

  getAdminOrderHistory(
    page: number,
    size: number,
    search: string,
    status: string
  ): Observable<PagedResult<OrderHistoryItem>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (search.trim()) params = params.set('search', search.trim());
    if (status) params = params.set('status', status);
    return this.http.get<ApiResponse<OrderHistoryItem[]>>(
      `${this.apiUrl}/api/v1/payments/orders/admin`,
      { headers: this.authHeaders(), params }
    ).pipe(map(response => ({
      items: response.data,
      currentPage: Math.max(0, (response.metadata?.currentPage ?? page + 1) - 1),
      pageSize: response.metadata?.pageSize ?? size,
      totalItems: response.metadata?.totalItems ?? response.data.length,
      totalPages: response.metadata?.totalPages ?? 1
    })));
  }

  retryAdminEnrollment(orderId: string): Observable<string> {
    return this.http.post<ApiResponse<string>>(
      `${this.apiUrl}/api/v1/payments/orders/admin/${encodeURIComponent(orderId)}/retry-enrollment`,
      {},
      { headers: this.authHeaders() }
    ).pipe(map(response => response.data));
  }

  getAdminTeacherRevenue(
    from: string,
    to: string,
    page: number,
    size: number
  ): Observable<RevenueReport<TeacherRevenueItem>> {
    const params = this.reportParams(from, to, page, size);
    return this.http.get<ApiResponse<RevenueReport<TeacherRevenueItem>>>(
      `${this.apiUrl}/api/v1/payments/reports/admin/teachers`,
      { headers: this.authHeaders(), params }
    ).pipe(map(response => response.data));
  }

  getAdminTeacherCourseRevenue(
    teacherId: string,
    from: string,
    to: string,
    page: number,
    size: number
  ): Observable<RevenueReport<CourseRevenueItem>> {
    const params = this.reportParams(from, to, page, size);
    return this.http.get<ApiResponse<RevenueReport<CourseRevenueItem>>>(
      `${this.apiUrl}/api/v1/payments/reports/admin/teachers/${encodeURIComponent(teacherId)}/courses`,
      { headers: this.authHeaders(), params }
    ).pipe(map(response => response.data));
  }

  getTeacherCourseRevenue(
    from: string,
    to: string,
    page: number,
    size: number
  ): Observable<RevenueReport<CourseRevenueItem>> {
    const params = this.reportParams(from, to, page, size);
    return this.http.get<ApiResponse<RevenueReport<CourseRevenueItem>>>(
      `${this.apiUrl}/api/v1/payments/reports/teacher/courses`,
      { headers: this.authHeaders(), params }
    ).pipe(map(response => response.data));
  }

  private reportParams(from: string, to: string, page: number, size: number): HttpParams {
    return new HttpParams()
      .set('from', from)
      .set('to', to)
      .set('page', page)
      .set('size', size);
  }
}
