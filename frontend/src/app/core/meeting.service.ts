import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../environments/environment';
import {
  CreateMeetingRequest,
  JoinMeetingResponse,
  Meeting,
  MeetingNotification,
  ParticipantMediaPermissions
} from './meeting.models';

interface ApiResponse<T> {
  data: T;
}

@Injectable({ providedIn: 'root' })
export class MeetingService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = environment.apiGatewayUrl;

  private authHeaders(): HttpHeaders {
    const token = localStorage.getItem('accessToken');
    return new HttpHeaders(token ? { Authorization: `Bearer ${token}` } : {});
  }

  getMeetings(): Observable<Meeting[]> {
    return this.http.get<ApiResponse<Meeting[]>>(`${this.apiUrl}/api/v1/meetings`, {
      headers: this.authHeaders()
    }).pipe(map(response => response.data ?? []));
  }

  getMeeting(meetingId: string): Observable<Meeting> {
    return this.http.get<ApiResponse<Meeting>>(`${this.apiUrl}/api/v1/meetings/${meetingId}`, {
      headers: this.authHeaders()
    }).pipe(map(response => response.data));
  }

  createMeeting(request: CreateMeetingRequest): Observable<Meeting> {
    return this.http.post<ApiResponse<Meeting>>(`${this.apiUrl}/api/v1/meetings`, request, {
      headers: this.authHeaders()
    }).pipe(map(response => response.data));
  }

  getJoinToken(meetingId: string): Observable<JoinMeetingResponse> {
    return this.http.post<ApiResponse<JoinMeetingResponse>>(
      `${this.apiUrl}/api/v1/meetings/${meetingId}/join-token`, {},
      { headers: this.authHeaders() }
    ).pipe(map(response => response.data));
  }

  updateParticipantMediaPermissions(
    meetingId: string,
    participantIdentity: string,
    permissions: ParticipantMediaPermissions
  ): Observable<void> {
    return this.http.put<ApiResponse<void>>(
      `${this.apiUrl}/api/v1/meetings/${meetingId}/participants/${encodeURIComponent(participantIdentity)}/media-permissions`,
      permissions,
      { headers: this.authHeaders() }
    ).pipe(map(() => undefined));
  }

  getNotifications(size = 30): Observable<MeetingNotification[]> {
    const params = new HttpParams().set('size', size);
    return this.http.get<ApiResponse<MeetingNotification[]>>(
      `${this.apiUrl}/api/v1/meeting-notifications`, {
        headers: this.authHeaders(),
        params
      }).pipe(map(response => response.data ?? []));
  }

  getUnreadCount(): Observable<number> {
    return this.http.get<ApiResponse<number>>(
      `${this.apiUrl}/api/v1/meeting-notifications/unread-count`,
      { headers: this.authHeaders() }
    ).pipe(map(response => response.data ?? 0));
  }

  markNotificationRead(notificationId: string): Observable<void> {
    return this.http.patch<ApiResponse<void>>(
      `${this.apiUrl}/api/v1/meeting-notifications/${notificationId}/read`, {},
      { headers: this.authHeaders() }
    ).pipe(map(() => undefined));
  }
}
