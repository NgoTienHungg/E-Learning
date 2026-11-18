import { Component, ElementRef, OnInit, ViewChild, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { AiService } from '../../../core/ai.service';
import { ChatMessage, ConversationSummary } from '../../../core/ai.models';
import { MarkdownPipe } from '../../../shared/pipes/markdown.pipe';

@Component({
  selector: 'app-ai-assistant-page',
  standalone: true,
  imports: [CommonModule, FormsModule, MarkdownPipe],
  templateUrl: './ai-assistant-page.component.html'
})
export class AiAssistantPageComponent implements OnInit {
  private readonly aiService = inject(AiService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  @ViewChild('scrollContainer') private scrollContainer?: ElementRef<HTMLDivElement>;

  conversations = signal<ConversationSummary[]>([]);
  activeConversationId = signal<string | null>(null);
  activeTitle = signal<string>('Cuộc trò chuyện mới');
  messages = signal<ChatMessage[]>([]);
  isStreaming = signal<boolean>(false);
  isLoadingDetail = signal<boolean>(false);
  sidebarOpen = signal<boolean>(true);
  inputText = '';

  readonly quickPrompts = [
    { title: '🔍 Tìm kiếm khóa học', desc: 'Gợi ý các khóa học Java, Spring Boot hoặc React tốt nhất' },
    { title: '🚀 Lộ trình nghề nghiệp', desc: 'Tư vấn lộ trình học từ con số 0 đến Backend Developer' },
    { title: '📊 Tiến độ cá nhân', desc: 'Xem danh sách và tiến độ các khóa học tôi đang học' },
    { title: '💡 Giải thích kiến thức', desc: 'Giải thích nguyên lý hoạt động của Microservices và Kafka' }
  ];

  ngOnInit(): void {
    this.loadConversations();

    this.route.queryParams.subscribe(params => {
      const convId = params['id'];
      if (convId) {
        this.selectConversation(convId);
      }
    });
  }

  loadConversations(): void {
    this.aiService.getConversations().subscribe({
      next: data => {
        this.conversations.set(data);
      },
      error: err => console.error('Lỗi tải danh sách hội thoại', err)
    });
  }

  startNewChat(): void {
    this.activeConversationId.set(null);
    this.activeTitle.set('Cuộc trò chuyện mới');
    this.messages.set([]);
    void this.router.navigate([], { queryParams: {} });
  }

  selectConversation(id: string): void {
    if (this.activeConversationId() === id && this.messages().length > 0) return;

    this.activeConversationId.set(id);
    this.isLoadingDetail.set(true);

    this.aiService.getConversationDetail(id).subscribe({
      next: detail => {
        this.activeTitle.set(detail.title || 'Cuộc trò chuyện');
        this.messages.set(detail.messages || []);
        this.isLoadingDetail.set(false);
        setTimeout(() => this.scrollToBottom(), 100);
      },
      error: err => {
        console.error('Lỗi khi tải chi tiết hội thoại', err);
        this.isLoadingDetail.set(false);
      }
    });
  }

  deleteConversation(event: Event, id: string): void {
    event.stopPropagation();
    if (!confirm('Bạn có chắc muốn xóa cuộc trò chuyện này?')) return;

    this.aiService.deleteConversation(id).subscribe({
      next: () => {
        this.conversations.update(list => list.filter(c => c.id !== id));
        if (this.activeConversationId() === id) {
          this.startNewChat();
        }
      },
      error: err => console.error('Lỗi khi xóa cuộc trò chuyện', err)
    });
  }

  sendQuickPrompt(promptText: string): void {
    this.inputText = promptText;
    this.sendMessage();
  }

  sendMessage(): void {
    const text = this.inputText.trim();
    if (!text || this.isStreaming()) return;

    const userMsg: ChatMessage = {
      senderType: 'USER',
      content: text,
      createdAt: new Date().toISOString()
    };

    const assistantMsg: ChatMessage = {
      senderType: 'ASSISTANT',
      content: '',
      isStreaming: true,
      createdAt: new Date().toISOString()
    };

    this.messages.update(list => [...list, userMsg, assistantMsg]);
    this.inputText = '';
    this.isStreaming.set(true);
    setTimeout(() => this.scrollToBottom(), 50);

    const convId = this.activeConversationId();

    this.aiService.sendMessageStream(convId, text).subscribe({
      next: chunk => {
        if (chunk.conversationId && !this.activeConversationId()) {
          this.activeConversationId.set(chunk.conversationId);
          this.loadConversations();
        }

        if (chunk.event === 'chunk' && chunk.text) {
          this.messages.update(list => {
            const updated = [...list];
            const last = updated[updated.length - 1];
            if (last && last.senderType === 'ASSISTANT') {
              last.content += chunk.text;
            }
            return updated;
          });
          this.scrollToBottom();
        }

        if (chunk.event === 'done') {
          this.messages.update(list => {
            const updated = [...list];
            const last = updated[updated.length - 1];
            if (last && last.senderType === 'ASSISTANT') {
              last.isStreaming = false;
              if (chunk.messageId) last.id = chunk.messageId;
            }
            return updated;
          });
          this.isStreaming.set(false);
          this.loadConversations();
          this.scrollToBottom();
        }
      },
      error: err => {
        console.error('Lỗi streaming:', err);
        this.messages.update(list => {
          const updated = [...list];
          const last = updated[updated.length - 1];
          if (last && last.senderType === 'ASSISTANT') {
            last.content = last.content || 'Đã xảy ra sự cố khi kết nối tới Zenki AI. Vui lòng thử lại sau.';
            last.isStreaming = false;
          }
          return updated;
        });
        this.isStreaming.set(false);
        this.scrollToBottom();
      }
    });
  }

  toggleSidebar(): void {
    this.sidebarOpen.update(v => !v);
  }

  private scrollToBottom(): void {
    if (this.scrollContainer) {
      this.scrollContainer.nativeElement.scrollTop = this.scrollContainer.nativeElement.scrollHeight;
    }
  }
}
