from pydantic import BaseModel


class ChatRequest(BaseModel):
    conversationId: str | None = None
    message: str


class ConversationCreateRequest(BaseModel):
    title: str | None = None


class AuthenticatedUser(BaseModel):
    user_id: str
    scope: str
    token: str
