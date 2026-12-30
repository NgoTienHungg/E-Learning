export interface ConversationSummary {
  id: string;
  title: string;
  status: 'ACTIVE' | 'ARCHIVED' | 'DELETED';
  createdAt: string;
  updatedAt: string;
}

export interface ChatMessage {
  id?: string;
  conversationId?: string;
  senderType: 'USER' | 'ASSISTANT' | 'SYSTEM' | 'TOOL';
  content: string;
  toolCallsData?: string;
  tokensUsed?: number;
  modelName?: string;
  createdAt?: string;
  isStreaming?: boolean;
}

export interface ConversationDetail {
  id: string;
  userId: string;
  title: string;
  status: 'ACTIVE' | 'ARCHIVED' | 'DELETED';
  createdAt: string;
  updatedAt: string;
  messages: ChatMessage[];
}

export interface StreamChatChunk {
  event: 'chunk' | 'done' | 'error';
  text?: string;
  conversationId?: string;
  messageId?: string;
}

export interface ApiResponse<T> {
  code: number;
  message: string;
  data: T;
  metadata?: {
    currentPage: number;
    pageSize: number;
    totalPages: number;
    totalItems: number;
  };
}

export interface AiCapability {
  role: 'STUDENT' | 'TEACHER' | 'ADMIN';
  label: string;
  quickPrompts: Array<{
    title: string;
    prompt: string;
  }>;
}
