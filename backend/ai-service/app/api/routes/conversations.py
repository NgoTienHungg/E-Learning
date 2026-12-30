import uuid

from fastapi import APIRouter, Depends, Query
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from app.api.dependencies import authenticated_user, database_session
from app.database import ChatConversation
from app.schemas.chat import AuthenticatedUser, ConversationCreateRequest
from app.services.chat_service import (
    api_response,
    conversation_response,
    conversation_summary,
    owned_conversation,
    utc_now,
)

router = APIRouter(prefix="/api/v1/ai/conversations", tags=["AI conversations"])


@router.post("")
def create_conversation(
    request: ConversationCreateRequest | None = None,
    user: AuthenticatedUser = Depends(authenticated_user),
    db: Session = Depends(database_session),
) -> dict:
    title = request.title.strip() if request and request.title and request.title.strip() else "Cuộc trò chuyện mới"
    now = utc_now()
    conversation = ChatConversation(
        id=str(uuid.uuid4()),
        user_id=user.user_id,
        title=title,
        status="ACTIVE",
        created_at=now,
        updated_at=now,
    )
    db.add(conversation)
    db.commit()
    db.refresh(conversation)
    return api_response(
        201,
        "Tạo cuộc trò chuyện thành công",
        conversation_response(db, conversation, include_messages=False) | {"messages": []},
    )


@router.get("")
def get_conversations(
    page: int = Query(default=0, ge=0),
    size: int = Query(default=20, ge=1, le=100),
    user: AuthenticatedUser = Depends(authenticated_user),
    db: Session = Depends(database_session),
) -> dict:
    filters = (ChatConversation.user_id == user.user_id, ChatConversation.status == "ACTIVE")
    total = db.scalar(select(func.count()).select_from(ChatConversation).where(*filters)) or 0
    conversations = db.scalars(
        select(ChatConversation)
        .where(*filters)
        .order_by(ChatConversation.updated_at.desc())
        .offset(page * size)
        .limit(size)
    ).all()
    total_pages = (total + size - 1) // size
    return api_response(
        200,
        "Lấy danh sách cuộc trò chuyện thành công",
        [conversation_summary(conversation) for conversation in conversations],
        {
            "currentPage": page,
            "pageSize": size,
            "totalPages": total_pages,
            "totalItems": total,
        },
    )


@router.get("/{conversation_id}")
def get_conversation(
    conversation_id: str,
    user: AuthenticatedUser = Depends(authenticated_user),
    db: Session = Depends(database_session),
) -> dict:
    conversation = owned_conversation(db, conversation_id, user.user_id)
    return api_response(
        200,
        "Lấy thông tin cuộc trò chuyện thành công",
        conversation_response(db, conversation, include_messages=True),
    )


@router.delete("/{conversation_id}")
def delete_conversation(
    conversation_id: str,
    user: AuthenticatedUser = Depends(authenticated_user),
    db: Session = Depends(database_session),
) -> dict:
    conversation = owned_conversation(db, conversation_id, user.user_id)
    conversation.status = "DELETED"
    conversation.updated_at = utc_now()
    db.commit()
    return api_response(200, "Xóa cuộc trò chuyện thành công", None)
