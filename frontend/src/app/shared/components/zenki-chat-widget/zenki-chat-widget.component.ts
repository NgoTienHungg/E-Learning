import { Component, ElementRef, ViewChild, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../../core/auth.service';
import { AiService } from '../../../core/ai.service';
import { ChatMessage } from '../../../core/ai.models';
import { MarkdownPipe } from '../../pipes/markdown.pipe';

@Component({
  selector: 'app-zenki-chat-widget',
  standalone: true,
  imports: [CommonModule, FormsModule, MarkdownPipe],
  templateUrl: './zenki-chat-widget.component.html'
})
export class ZenkiChatWidgetComponent {
  private readonly authService = inject(AuthService);
  private readonly aiService = inject(AiService);
  private readonly router = inject(Router);

  @ViewChild('scrollContainer') private scrollContainer?: ElementRef<HTMLDivElement>;

  isOpen = signal<boolean>(false);
  isStreaming = signal<boolean>(false);
  messages = signal<ChatMessage[]>([]);
  inputText = '';
  activeConversationId: string | null = null;

  readonly quickPrompts = [
    '🔍 Tìm khóa học Java cho người mới',
    '📊 Xem tiến độ học tập của tôi',
    '🚀 Lộ trình trở thành Fullstack Web',
    '💡 Khóa học nào đang được miễn phí?'
  ];

  get isVisible(): boolean {
    if (!this.authService.isAuthenticated()) return false;
    const url = this.router.url.split('?')[0];
    return !(
      url === '/login' ||
      url === '/admin/login' ||
      url === '/select-role' ||
      url === '/ai-assistant'
    );
  }

  toggleWidget(): void {
    this.isOpen.update(v => !v);
    if (this.isOpen()) {
      setTimeout(() => this.scrollToBottom(), 100);
    }
  }

  closeWidget(): void {
    this.isOpen.set(false);
  }

  openFullScreen(): void {
    this.isOpen.set(false);
    void this.router.navigate(['/ai-assistant'], {
      queryParams: this.activeConversationId ? { id: this.activeConversationId } : undefined
    });
  }

  startNewChat(): void {
    this.activeConversationId = null;
    this.messages.set([]);
  }

  sendQuickPrompt(promptText: string): void {
    this.inputText = promptText;
    this.sendMessage();
  }

  sendMessage(): void {
    const text = this.inputText.trim();
    if (!text || this.isStreaming()) return;

    // 1. Add user message
    const userMsg: ChatMessage = {
      senderType: 'USER',
      content: text,
      createdAt: new Date().toISOString()
    };

    // 2. Add placeholder assistant message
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

    // 3. Call streaming API
    this.aiService.sendMessageStream(this.activeConversationId, text).subscribe({
      next: chunk => {
        if (chunk.conversationId) {
          this.activeConversationId = chunk.conversationId;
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
          this.scrollToBottom();
        }
      },
      error: err => {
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

  private scrollToBottom(): void {
    if (this.scrollContainer) {
      this.scrollContainer.nativeElement.scrollTop = this.scrollContainer.nativeElement.scrollHeight;
    }
  }
}
