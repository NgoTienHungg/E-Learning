import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../environments/environment';
import { AiCapability, ApiResponse, ConversationDetail, ConversationSummary, StreamChatChunk } from './ai.models';

@Injectable({ providedIn: 'root' })
export class AiService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = environment.apiGatewayUrl;

  private authHeaders(): HttpHeaders {
    const token = localStorage.getItem('accessToken');
    return new HttpHeaders(token ? { Authorization: `Bearer ${token}` } : {});
  }

  getCapabilities(): Observable<AiCapability> {
    return this.http.get<ApiResponse<AiCapability>>(
      `${this.apiUrl}/api/v1/ai/capabilities`,
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data));
  }

  getConversations(page = 0, size = 20): Observable<ConversationSummary[]> {
    return this.http.get<ApiResponse<ConversationSummary[]>>(
      `${this.apiUrl}/api/v1/ai/conversations?page=${page}&size=${size}`,
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data || []));
  }

  getConversationDetail(id: string): Observable<ConversationDetail> {
    return this.http.get<ApiResponse<ConversationDetail>>(
      `${this.apiUrl}/api/v1/ai/conversations/${id}`,
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data));
  }

  createConversation(title?: string): Observable<ConversationDetail> {
    return this.http.post<ApiResponse<ConversationDetail>>(
      `${this.apiUrl}/api/v1/ai/conversations`,
      { title },
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data));
  }

  deleteConversation(id: string): Observable<void> {
    return this.http.delete<ApiResponse<void>>(
      `${this.apiUrl}/api/v1/ai/conversations/${id}`,
      { headers: this.authHeaders() }
    ).pipe(map(() => undefined));
  }

  sendMessageStream(conversationId: string | null, message: string): Observable<StreamChatChunk> {
    return new Observable<StreamChatChunk>(observer => {
      const token = localStorage.getItem('accessToken');
      const url = `${this.apiUrl}/api/v1/ai/chat/stream`;
      const controller = new AbortController();

      fetch(url, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Accept': 'text/event-stream',
          'Authorization': token ? `Bearer ${token}` : ''
        },
        body: JSON.stringify({ conversationId, message }),
        signal: controller.signal
      })
      .then(async response => {
        if (!response.ok) {
          throw new Error(`Yêu cầu AI thất bại với mã lỗi: ${response.status}`);
        }
        if (!response.body) {
          throw new Error('Trình duyệt không hỗ trợ đọc ReadableStream.');
        }

        const reader = response.body.getReader();
        const decoder = new TextDecoder('utf-8');
        let buffer = '';

        try {
          while (true) {
            const { done, value } = await reader.read();
            if (done) break;

            buffer += decoder.decode(value, { stream: true });
            const lines = buffer.split('\n');
            buffer = lines.pop() ?? '';

            for (const line of lines) {
              const trimmed = line.trim();
              if (trimmed.startsWith('data:')) {
                const jsonStr = trimmed.substring(5).trim();
                if (jsonStr) {
                  try {
                    const chunk: StreamChatChunk = JSON.parse(jsonStr);
                    observer.next(chunk);
                    if (chunk.event === 'done') {
                      observer.complete();
                      return;
                    }
                  } catch (e) {
                    // Ignore transient malformed JSON
                  }
                }
              }
            }
          }

          if (buffer.trim().startsWith('data:')) {
            try {
              const chunk: StreamChatChunk = JSON.parse(buffer.trim().substring(5).trim());
              observer.next(chunk);
            } catch (e) {}
          }

          observer.complete();
        } catch (err) {
          observer.error(err);
        }
      })
      .catch(err => {
        if (err.name !== 'AbortError') {
          observer.error(err);
        }
      });

      return () => {
        controller.abort();
      };
    });
  }
}
