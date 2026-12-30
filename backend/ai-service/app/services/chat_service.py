import json
import re
import uuid
from datetime import datetime, timezone
from typing import Any

from fastapi import HTTPException
from google.genai import types
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.core.config import CHAT_MODEL
from app.database import ChatConversation, ChatMessage
from app.schemas.chat import AuthenticatedUser, ChatRequest
from app.services.gemini_service import gemini_error, get_client
from app.services.rag_service import retrieve_matches
from app.services.role_prompt_service import role_prompt

def utc_now() -> datetime:
    return datetime.now(timezone.utc).replace(tzinfo=None)


def api_response(code: int, message: str, data: Any, meta_data: dict | None = None) -> dict:
    return {"code": code, "message": message, "data": data, "metaData": meta_data}


def message_response(message: ChatMessage) -> dict:
    tool_calls = message.tool_calls_data
    if tool_calls is not None and not isinstance(tool_calls, str):
        tool_calls = json.dumps(tool_calls, ensure_ascii=False)
    return {
        "id": message.id,
        "conversationId": message.conversation_id,
        "senderType": message.sender_type,
        "content": message.content,
        "toolCallsData": tool_calls,
        "tokensUsed": message.tokens_used,
        "modelName": message.model_name,
        "createdAt": message.created_at,
    }


def conversation_response(
    db: Session,
    conversation: ChatConversation,
    include_messages: bool,
) -> dict:
    result = {
        "id": conversation.id,
        "userId": conversation.user_id,
        "title": conversation.title,
        "status": conversation.status,
        "createdAt": conversation.created_at,
        "updatedAt": conversation.updated_at,
    }
    if include_messages:
        messages = db.scalars(
            select(ChatMessage)
            .where(ChatMessage.conversation_id == conversation.id)
            .order_by(ChatMessage.created_at.asc())
        ).all()
        result["messages"] = [message_response(message) for message in messages]
    return result


def conversation_summary(conversation: ChatConversation) -> dict:
    return {
        "id": conversation.id,
        "title": conversation.title,
        "status": conversation.status,
        "createdAt": conversation.created_at,
        "updatedAt": conversation.updated_at,
    }


def owned_conversation(db: Session, conversation_id: str, user_id: str) -> ChatConversation:
    conversation = db.get(ChatConversation, conversation_id)
    if conversation is None:
        raise HTTPException(status_code=404, detail="Không tìm thấy cuộc trò chuyện")
    if conversation.user_id != user_id:
        raise HTTPException(status_code=403, detail="Bạn không có quyền truy cập cuộc trò chuyện này")
    return conversation


def format_matches(matches: list[dict]) -> str:
    formatted = []
    for match in matches:
        metadata = match["metadata"]
        source = " / ".join(
            str(metadata.get(field) or "Không rõ")
            for field in ("courseTitle", "lessonTitle", "filename")
        )
        chunk_number = metadata.get("chunk", "?")
        formatted.append(
            f"[Nguồn: {source} (đoạn {chunk_number})]\n{match['text']}"
        )
    return "\n\n".join(formatted)


def system_prompt(
    matches: list[dict],
    history: list[ChatMessage],
    user: AuthenticatedUser | None = None,
    role_context: dict | None = None,
) -> str:
    additions = []
    if history:
        history_lines = [
            f"{'Người dùng' if message.sender_type == 'USER' else 'Zenki AI'}: {message.content}"
            for message in history
        ]
        additions.append("--- LỊCH SỬ TRÒ CHUYỆN GẦN ĐÂY ---\n" + "\n".join(history_lines))
    rag_context = format_matches(matches)
    if rag_context:
        additions.append("--- TÀI LIỆU RAG ĐƯỢC TRUY XUẤT ---\n" + rag_context)
    if role_context:
        additions.append(
            "--- DỮ LIỆU VẬN HÀNH ĐƯỢC PHÉP TRUY CẬP ---\n"
            + json.dumps(role_context, ensure_ascii=False, default=str)
        )
    base_prompt = role_prompt(user)
    if not additions:
        return base_prompt
    return base_prompt + "\n\n[NGỮ CẢNH BỔ SUNG]\n" + "\n\n".join(additions)


def gemini_contents(history: list[ChatMessage], message: str) -> list[types.Content]:
    contents = [
        types.Content(
            role="user" if item.sender_type == "USER" else "model",
            parts=[types.Part(text=item.content)],
        )
        for item in history
    ]
    contents.append(types.Content(role="user", parts=[types.Part(text=message)]))
    return contents


def prepare_chat(
    db: Session,
    request: ChatRequest,
    user: AuthenticatedUser,
) -> tuple[ChatConversation, ChatMessage, list[ChatMessage], str]:
    message = request.message.strip()
    if not message:
        raise HTTPException(status_code=400, detail="Nội dung tin nhắn không được để trống")
    if request.conversationId:
        conversation = owned_conversation(db, request.conversationId, user.user_id)
        if conversation.status == "DELETED":
            raise HTTPException(status_code=400, detail="Cuộc trò chuyện đã bị xóa")
    else:
        words = re.sub(r"\s+", " ", message).split(" ")
        title = " ".join(words[:7])
        if len(words) > 7:
            title += "..."
        conversation = ChatConversation(
            id=str(uuid.uuid4()),
            user_id=user.user_id,
            title=title[:100],
            status="ACTIVE",
            created_at=utc_now(),
            updated_at=utc_now(),
        )
        db.add(conversation)
        db.commit()
        db.refresh(conversation)

    history = db.scalars(
        select(ChatMessage)
        .where(ChatMessage.conversation_id == conversation.id)
        .order_by(ChatMessage.created_at.desc())
        .limit(5)
    ).all()
    history.reverse()
    user_message = ChatMessage(
        id=str(uuid.uuid4()),
        conversation_id=conversation.id,
        sender_type="USER",
        content=message,
        created_at=utc_now(),
    )
    db.add(user_message)
    conversation.updated_at = utc_now()
    db.commit()
    db.refresh(user_message)
    return conversation, user_message, history, message


def generate_reply(message: str, history: list[ChatMessage], context: str) -> str:
    try:
        response = get_client().models.generate_content(
            model=CHAT_MODEL,
            contents=gemini_contents(history, message),
            config=types.GenerateContentConfig(
                system_instruction=context,
                temperature=0.4,
            ),
        )
    except HTTPException:
        raise
    except Exception as exc:
        raise gemini_error(exc) from exc
    if not response.text or not response.text.strip():
        raise HTTPException(status_code=502, detail="Gemini returned an empty response")
    return response.text.strip()
