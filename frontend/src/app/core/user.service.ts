import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../environments/environment';

export interface UserProfile {
  id: string;
  username: string;
  fullName: string;
  role: string;
  avatarUrl: string | null;
  accountStatus: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface UserPage {
  users: UserProfile[];
  currentPage: number;
  pageSize: number;
  totalItems: number;
  totalPages: number;
}

export type AccountStatus = 'ACTIVE' | 'LOCKED';

interface ApiResponse<T> {
  data: T;
  metadata?: {
    currentPage: number;
    pageSize: number;
    totalItems: number;
    totalPages: number;
  };
}

@Injectable({ providedIn: 'root' })
export class UserService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = environment.apiGatewayUrl;

  getMyProfile(): Observable<UserProfile> {
    return this.http.get<ApiResponse<UserProfile>>(`${this.apiUrl}/users/me`, {
      headers: this.authorizationHeaders()
    }).pipe(map(response => response.data));
  }

  updateMyProfile(fullName: string): Observable<UserProfile> {
    return this.http.patch<ApiResponse<UserProfile>>(`${this.apiUrl}/users/me`, { fullName }, {
      headers: this.authorizationHeaders()
    }).pipe(map(response => response.data));
  }

  uploadMyAvatar(file: File): Observable<UserProfile> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post<ApiResponse<UserProfile>>(`${this.apiUrl}/users/me/avatar`, formData, {
      headers: this.authorizationHeaders()
    }).pipe(map(response => response.data));
  }

  getUsers(page: number, size: number): Observable<UserPage> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<ApiResponse<UserProfile[]>>(`${this.apiUrl}/users/admin`, {
      headers: this.authorizationHeaders(),
      params
    }).pipe(map(response => ({
      users: response.data,
      currentPage: response.metadata?.currentPage ?? page + 1,
      pageSize: response.metadata?.pageSize ?? size,
      totalItems: response.metadata?.totalItems ?? response.data.length,
      totalPages: response.metadata?.totalPages ?? 1
    })));
  }

  updateAccountStatus(userId: string, accountStatus: AccountStatus): Observable<UserProfile> {
    return this.http.patch<ApiResponse<UserProfile>>(
      `${this.apiUrl}/users/admin/${userId}/status`,
      { accountStatus },
      { headers: this.authorizationHeaders() }
    ).pipe(map(response => response.data));
  }

  updateAdminPassword(userId: string, newPassword: string): Observable<UserProfile> {
    return this.http.patch<ApiResponse<UserProfile>>(
      `${this.apiUrl}/users/admin/${userId}/password`,
      { newPassword },
      { headers: this.authorizationHeaders() }
    ).pipe(map(response => response.data));
  }

  private authorizationHeaders(): HttpHeaders {
    const token = localStorage.getItem('accessToken');
    return new HttpHeaders(token ? { Authorization: `Bearer ${token}` } : {});
  }
}
