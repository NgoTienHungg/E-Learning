import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../environments/environment';

export interface MediaResponse {
  id: string;
  fileName?: string;
  originalFileName: string;
  contentType?: string;
  size: number;
  url?: string;
  bucket?: string;
  status: string;
  hlsMasterPath?: string;
  hlsMasterUrl?: string;
  durationSeconds?: number;
  errorMessage?: string;
}

interface ApiResponse<T> {
  code: number;
  message: string;
  data: T;
}

@Injectable({ providedIn: 'root' })
export class MediaService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = environment.apiGatewayUrl;

  private authHeaders(): HttpHeaders {
    const token = localStorage.getItem('accessToken');
    return new HttpHeaders(token ? { Authorization: `Bearer ${token}` } : {});
  }

  uploadFile(file: File, folder?: string): Observable<MediaResponse> {
    const formData = new FormData();
    formData.append('file', file);
    if (folder) formData.append('folder', folder);

    return this.http.post<ApiResponse<MediaResponse>>(`${this.apiUrl}/media/upload`, formData, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  uploadVideo(file: File, lessonId?: string): Observable<MediaResponse> {
    const formData = new FormData();
    formData.append('file', file);
    if (lessonId) formData.append('lessonId', lessonId);

    return this.http.post<ApiResponse<MediaResponse>>(`${this.apiUrl}/media/upload-video`, formData, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  getMediaStatus(mediaId: string): Observable<MediaResponse> {
    return this.http.get<ApiResponse<MediaResponse>>(`${this.apiUrl}/media/status/${mediaId}`, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  getPresignedUrl(objectName: string, expiry = 86400): Observable<string> {
    return this.http.get<ApiResponse<string>>(`${this.apiUrl}/media/presigned-url`, {
      headers: this.authHeaders(),
      params: { objectName, expiry }
    }).pipe(map(res => res.data));
  }
}
