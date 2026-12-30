import json
import logging
import uuid
from pathlib import Path
from typing import Any

from fastapi import APIRouter, Depends, File, Form, HTTPException, UploadFile
from fastapi.responses import StreamingResponse
from google.genai import types
from sqlalchemy.orm import Session

from app.api.dependencies import authenticated_user, database_session
from app.core.config import CHAT_MODEL, MAX_FILE_BYTES
from app.database import ChatConversation, ChatMessage, SessionLocal
from app.schemas.chat import AuthenticatedUser, ChatRequest
from app.services.chat_service import (
    api_response,
    generate_reply,
    gemini_contents,
    message_response,
    prepare_chat,
    system_prompt,
    utc_now,
)
from app.services.gemini_service import get_client
from app.services.rag_service import (
    authorized_course,
    course_api_get,
    download_course_document,
    index_document,
    lesson_from_curriculum,
    retrieve_matches,
    sync_course_documents as sync_course_documents_service,
    sync_published_courses,
)
from app.services.role_context_service import build_role_context
from app.services.role_prompt_service import ai_capabilities

logger = logging.getLogger(__name__)
router = APIRouter(prefix="/api/v1/ai", tags=["AI"])


@router.get("/capabilities")
def get_ai_capabilities(
    user: AuthenticatedUser = Depends(authenticated_user),
) -> dict:
    return api_response(
        200,
        "Lấy cấu hình chatbot theo vai trò thành công",
        ai_capabilities(user.scope),
    )


@router.post("/knowledge")
def index_lesson_document(
    course_id: str = Form(alias="courseId"),
    lesson_id: str = Form(alias="lessonId"),
    file: UploadFile = File(...),
    user: AuthenticatedUser = Depends(authenticated_user),
) -> dict:
    filename = Path(file.filename or "").name
    if not filename:
        raise HTTPException(status_code=400, detail="Tên tệp tải lên không hợp lệ")
    data = file.file.read(MAX_FILE_BYTES + 1)
    if not data:
        raise HTTPException(status_code=400, detail="Tệp tải lên đang trống")
    if len(data) > MAX_FILE_BYTES:
        raise HTTPException(status_code=413, detail="Kích thước tệp tối đa là 10 MiB")

    course = authorized_course(course_id, user)
    lesson = lesson_from_curriculum(course_id, lesson_id, user.token)
    result = index_document(
        filename=filename,
        data=data,
        course_id=course_id,
        course_title=course.get("title") or "Không rõ",
        lesson_id=lesson_id,
        lesson_title=lesson.get("title") or "Không rõ",
        teacher_id=course.get("teacherId") or "",
        is_free=bool(course.get("isFree")),
    )
    return api_response(200, "Nạp tài liệu vào RAG thành công", result)


@router.post("/knowledge/sync/published")
def sync_published_knowledge(
    user: AuthenticatedUser = Depends(authenticated_user),
) -> dict:
    result = sync_published_courses(user)
    return api_response(200, "Đồng bộ tài liệu các khóa học đã xuất bản thành công", result)


@router.post("/knowledge/sync/{course_id}")
def sync_course_documents(
    course_id: str,
    user: AuthenticatedUser = Depends(authenticated_user),
) -> dict:
    result = sync_course_documents_service(course_id, user)
    return api_response(200, "Đồng bộ tài liệu khóa học vào RAG thành công", result)


@router.post("/chat")
def chat(
    request: ChatRequest,
    user: AuthenticatedUser = Depends(authenticated_user),
    db: Session = Depends(database_session),
) -> dict:
    get_client()
    conversation, user_message, history, message = prepare_chat(db, request, user)
    matches = retrieve_matches(message, user)
    role_context = build_role_context(message, user)
    reply = generate_reply(
        message,
        history,
        system_prompt(matches, history, user, role_context),
    )
    assistant_message = ChatMessage(
        id=str(uuid.uuid4()),
        conversation_id=conversation.id,
        sender_type="ASSISTANT",
        content=reply,
        model_name=CHAT_MODEL,
        created_at=utc_now(),
    )
    db.add(assistant_message)
    conversation.updated_at = utc_now()
    db.commit()
    db.refresh(assistant_message)
    return api_response(
        200,
        "Gửi tin nhắn thành công",
        {
            "conversationId": conversation.id,
            "reply": reply,
            "model": CHAT_MODEL,
            "userMessage": message_response(user_message),
            "assistantMessage": message_response(assistant_message),
        },
    )


@router.post("/chat/stream")
def stream_chat(
    request: ChatRequest,
    user: AuthenticatedUser = Depends(authenticated_user),
    db: Session = Depends(database_session),
) -> StreamingResponse:
    get_client()
    conversation, _, history, message = prepare_chat(db, request, user)
    matches = retrieve_matches(message, user)
    role_context = build_role_context(message, user)
    prompt = system_prompt(matches, history, user, role_context)
    conversation_id = conversation.id
    db.close()

    def event(event_name: str, **data: Any) -> str:
        payload = {"event": event_name, **data}
        return f"event: {event_name}\ndata: {json.dumps(payload, ensure_ascii=False)}\n\n"

    def generate():
        full_response = []
        try:
            for response in get_client().models.generate_content_stream(
                model=CHAT_MODEL,
                contents=gemini_contents(history, message),
                config=types.GenerateContentConfig(
                    system_instruction=prompt,
                    temperature=0.4,
                ),
            ):
                text = response.text
                if text:
                    full_response.append(text)
                    yield event("chunk", text=text, conversationId=conversation_id)
            complete_reply = "".join(full_response).strip()
            if not complete_reply:
                raise RuntimeError("Gemini returned an empty response")
            with SessionLocal() as stream_db:
                assistant_message = ChatMessage(
                    id=str(uuid.uuid4()),
                    conversation_id=conversation_id,
                    sender_type="ASSISTANT",
                    content=complete_reply,
                    model_name=CHAT_MODEL,
                    created_at=utc_now(),
                )
                stream_db.add(assistant_message)
                conversation_record = stream_db.get(ChatConversation, conversation_id)
                if conversation_record is None:
                    raise RuntimeError("Conversation disappeared during stream")
                conversation_record.updated_at = utc_now()
                stream_db.commit()
                stream_db.refresh(assistant_message)
            yield event(
                "done",
                conversationId=conversation_id,
                messageId=assistant_message.id,
            )
        except Exception:
            logger.exception("Streaming Gemini response failed")
            yield event(
                "error",
                text="Đã xảy ra sự cố trong quá trình giao tiếp với AI. Vui lòng thử lại sau.",
                conversationId=conversation_id,
            )

    return StreamingResponse(generate(), media_type="text/event-stream")
