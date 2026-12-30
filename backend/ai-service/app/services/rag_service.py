import logging
from urllib.parse import unquote, urlsplit

import httpx
import numpy as np
from fastapi import HTTPException

from app.core.config import (
    COURSE_SERVICE_URL,
    MAX_FILE_BYTES,
    MAX_MATCHES,
    MEDIA_SERVICE_URL,
    MINIO_BUCKET,
    SEARCH_CANDIDATES,
    SIMILARITY_THRESHOLD,
)
from app.repositories import vector_store
from app.schemas.chat import AuthenticatedUser
from app.services.document_service import load_text, semantic_split
from app.services.gemini_service import embed

logger = logging.getLogger(__name__)


def course_api_get(path: str, token: str, allow_missing: bool = False) -> dict | list | None:
    try:
        response = httpx.get(
            f"{COURSE_SERVICE_URL}{path}",
            headers={"Authorization": f"Bearer {token}"},
            timeout=10.0,
        )
    except httpx.HTTPError as exc:
        logger.exception("Course service request failed: %s", path)
        raise HTTPException(status_code=503, detail="Không thể xác minh quyền truy cập khóa học") from exc
    if response.status_code == 404 and allow_missing:
        return None
    if response.status_code != 200:
        logger.error("Course service returned status %s for %s", response.status_code, path)
        raise HTTPException(status_code=503, detail="Không thể xác minh quyền truy cập khóa học")
    try:
        payload = response.json()
    except ValueError as exc:
        raise HTTPException(status_code=503, detail="Phản hồi course-service không hợp lệ") from exc
    return payload.get("data") if isinstance(payload, dict) else None


def authorized_course(course_id: str, user: AuthenticatedUser) -> dict:
    if user.scope not in ("ROLE_TEACHER", "ROLE_ADMIN"):
        raise HTTPException(status_code=403, detail="Chỉ giảng viên hoặc quản trị viên mới được nạp tài liệu")
    course = course_api_get(f"/api/v1/courses/{course_id}", user.token, allow_missing=True)
    if not course:
        raise HTTPException(status_code=404, detail="Không tìm thấy khóa học")
    if user.scope != "ROLE_ADMIN" and course.get("teacherId") != user.user_id:
        raise HTTPException(status_code=403, detail="Bạn chỉ được nạp tài liệu cho khóa học của mình")
    if str(course.get("publishStatus", "")).upper() != "PUBLISHED":
        raise HTTPException(status_code=400, detail="Chỉ có thể nạp tài liệu của khóa học đã xuất bản")
    return course


def lesson_from_curriculum(course_id: str, lesson_id: str, token: str) -> dict:
    curriculum = course_api_get(f"/api/v1/courses/{course_id}/curriculum", token)
    if isinstance(curriculum, dict) and isinstance(curriculum.get("chapters"), list):
        for chapter in curriculum["chapters"]:
            if not isinstance(chapter, dict) or not isinstance(chapter.get("lessons"), list):
                continue
            for lesson in chapter["lessons"]:
                if isinstance(lesson, dict) and lesson.get("id") == lesson_id:
                    return lesson
    raise HTTPException(status_code=404, detail="Bài học không thuộc khóa học đã chọn")


def document_object_name(document_url: str) -> str:
    parsed = urlsplit(document_url.strip())
    path = unquote(parsed.path).strip("/")
    parts = path.split("/")
    if MINIO_BUCKET in parts:
        object_name = "/".join(parts[parts.index(MINIO_BUCKET) + 1 :])
    elif not parsed.scheme:
        object_name = path
    else:
        raise HTTPException(status_code=422, detail="Không xác định được object MinIO từ documentUrl")
    if not object_name or any(part in ("", ".", "..") for part in object_name.split("/")):
        raise HTTPException(status_code=422, detail="documentUrl không hợp lệ")
    return object_name


def download_course_document(document_url: str, user: AuthenticatedUser) -> tuple[str, bytes]:
    object_name = document_object_name(document_url)
    try:
        with httpx.stream(
            "GET",
            f"{MEDIA_SERVICE_URL}/media/download",
            params={"objectName": object_name},
            headers={"Authorization": f"Bearer {user.token}"},
            timeout=30.0,
        ) as response:
            if response.status_code == 404:
                raise HTTPException(status_code=404, detail="Không tìm thấy tài liệu trên MinIO")
            if response.status_code != 200:
                logger.error("Media service returned status %s for %s", response.status_code, object_name)
                raise HTTPException(status_code=502, detail="Không thể tải tài liệu từ MinIO")
            data = bytearray()
            for block in response.iter_bytes():
                data.extend(block)
                if len(data) > MAX_FILE_BYTES:
                    raise HTTPException(status_code=413, detail="Kích thước tệp tối đa là 10 MiB")
    except httpx.HTTPError as exc:
        logger.exception("MinIO document download failed for %s", object_name)
        raise HTTPException(status_code=503, detail="Không thể tải tài liệu từ media-service") from exc
    filename = object_name.rsplit("/", 1)[-1]
    return filename, bytes(data)


def get_enrolled_course_ids(user: AuthenticatedUser) -> set[str]:
    course_ids: set[str] = set()
    page = 0
    while page < 1000:
        data = course_api_get(
            f"/api/v1/enrollments/my-courses?page={page}&size=100",
            user.token,
        )
        if not isinstance(data, dict) or not isinstance(data.get("content"), list):
            raise HTTPException(status_code=503, detail="Không thể xác minh quyền ghi danh khóa học")
        for enrollment in data["content"]:
            if (
                isinstance(enrollment, dict)
                and str(enrollment.get("enrollmentStatus", "")).upper() != "CANCELLED"
                and enrollment.get("courseId")
            ):
                course_ids.add(enrollment["courseId"])
        if data.get("last") is True or len(data["content"]) < 100:
            return course_ids
        page += 1
    raise HTTPException(status_code=503, detail="Số trang ghi danh vượt quá giới hạn xử lý")


def index_document(
    filename: str,
    data: bytes,
    course_id: str,
    course_title: str,
    lesson_id: str,
    lesson_title: str,
    teacher_id: str,
    is_free: bool,
    document_url: str | None = None,
) -> dict:
    text = load_text(filename, data)
    text_chunks = semantic_split(text)
    if not text_chunks:
        raise HTTPException(status_code=422, detail="No extractable text found in file")

    source_id = f"{course_id}:{lesson_id}"
    vectors = embed(text_chunks, "RETRIEVAL_DOCUMENT")
    new_chunks = [
        {
            "text": chunk,
            "metadata": {
                "sourceId": source_id,
                "courseId": course_id,
                "courseTitle": course_title,
                "lessonId": lesson_id,
                "lessonTitle": lesson_title,
                "teacherId": teacher_id,
                "free": is_free,
                "filename": filename,
                "chunk": position,
                "documentObject": document_object_name(document_url) if document_url else None,
            },
        }
        for position, chunk in enumerate(text_chunks)
    ]
    vector_store.replace_source(source_id, new_chunks, vectors)
    return {"sourceId": source_id, "chunksIndexed": len(new_chunks)}


def sync_course_documents(course_id: str, user: AuthenticatedUser) -> dict:
    course = authorized_course(course_id, user)
    curriculum = course_api_get(f"/api/v1/courses/{course_id}/curriculum", user.token)
    if not isinstance(curriculum, dict) or not isinstance(curriculum.get("chapters"), list):
        raise HTTPException(status_code=502, detail="Course service returned an invalid curriculum")

    documents = []
    for chapter in curriculum["chapters"]:
        if not isinstance(chapter, dict) or not isinstance(chapter.get("lessons"), list):
            continue
        documents.extend(
            lesson
            for lesson in chapter["lessons"]
            if isinstance(lesson, dict)
            and isinstance(lesson.get("id"), str)
            and isinstance(lesson.get("documentUrl"), str)
            and lesson["documentUrl"].strip()
        )

    active_sources = {
        f"{course_id}:{lesson['id']}"
        for lesson in documents
    }
    indexed = []
    skipped = []
    for lesson in documents:
        source_id = f"{course_id}:{lesson['id']}"
        document_url = lesson["documentUrl"].strip()
        document_object = document_object_name(document_url)
        metadata = {
            "courseTitle": course.get("title") or "Không rõ",
            "lessonTitle": lesson.get("title") or "Không rõ",
            "teacherId": course.get("teacherId") or "",
            "free": bool(course.get("isFree")),
            "documentObject": document_object,
        }
        if vector_store.source_is_current(source_id, document_object):
            vector_store.update_source_metadata(source_id, metadata)
            skipped.append(lesson["id"])
            continue

        filename, data = download_course_document(document_url, user)
        result = index_document(
            filename=filename,
            data=data,
            course_id=course_id,
            course_title=metadata["courseTitle"],
            lesson_id=lesson["id"],
            lesson_title=metadata["lessonTitle"],
            teacher_id=metadata["teacherId"],
            is_free=metadata["free"],
            document_url=document_url,
        )
        indexed.append({"lessonId": lesson["id"], **result})

    removed_sources = []
    for source_id in vector_store.source_ids_for_course(course_id) - active_sources:
        removed_sources.append(
            {"sourceId": source_id, "chunksRemoved": vector_store.remove_source(source_id)}
        )

    return {
        "courseId": course_id,
        "documentsFound": len(documents),
        "documentsIndexed": len(indexed),
        "documentsSkipped": len(skipped),
        "chunksIndexed": sum(item["chunksIndexed"] for item in indexed),
        "lessons": indexed,
        "skippedLessonIds": skipped,
        "sourcesRemoved": removed_sources,
    }


def sync_published_courses(user: AuthenticatedUser) -> dict:
    if user.scope == "ROLE_ADMIN":
        path_template = "/api/v1/courses/admin?status=PUBLISHED&page={page}&size=100"
    elif user.scope == "ROLE_TEACHER":
        path_template = "/api/v1/courses/teacher/my-courses?status=PUBLISHED&page={page}&size=100"
    else:
        raise HTTPException(status_code=403, detail="Chỉ giảng viên hoặc quản trị viên mới được đồng bộ RAG")

    results = []
    page = 0
    while page < 1000:
        courses = course_api_get(path_template.format(page=page), user.token)
        if not isinstance(courses, list):
            raise HTTPException(status_code=502, detail="Course service returned an invalid course list")
        for course in courses:
            if not isinstance(course, dict) or not isinstance(course.get("id"), str):
                raise HTTPException(status_code=502, detail="Course service returned an invalid course")
            results.append(sync_course_documents(course["id"], user))
        if len(courses) < 100:
            return {
                "coursesProcessed": len(results),
                "documentsFound": sum(item["documentsFound"] for item in results),
                "documentsIndexed": sum(item["documentsIndexed"] for item in results),
                "documentsSkipped": sum(item["documentsSkipped"] for item in results),
                "chunksIndexed": sum(item["chunksIndexed"] for item in results),
                "courses": results,
            }
        page += 1
    raise HTTPException(status_code=503, detail="Số trang khóa học vượt quá giới hạn xử lý")


def retrieve_matches(query: str, user: AuthenticatedUser) -> list[dict]:
    if not query.strip() or not vector_store.has_vectors():
        return []
    query_vector = embed([query], "QUESTION_ANSWERING")
    candidates = [
        {"text": chunk["text"], "metadata": chunk["metadata"], "score": score}
        for score, chunk in vector_store.search(query_vector, SEARCH_CANDIDATES)
        if score >= SIMILARITY_THRESHOLD
    ]

    enrolled_ids = set() if user.scope == "ROLE_ADMIN" else get_enrolled_course_ids(user)
    courses: dict[str, dict | None] = {}
    matches = []
    for match in candidates:
        metadata = match["metadata"]
        course_id = metadata.get("courseId")
        if not course_id:
            continue
        if course_id not in courses:
            courses[course_id] = course_api_get(
                f"/api/v1/courses/{course_id}", user.token, allow_missing=True
            )
        course = courses[course_id]
        if not course or str(course.get("publishStatus", "")).upper() != "PUBLISHED":
            continue
        has_access = (
            user.scope == "ROLE_ADMIN"
            or bool(course.get("isFree"))
            or course_id in enrolled_ids
            or course.get("teacherId") == user.user_id
        )
        if not has_access:
            continue
        matches.append(match)
        if len(matches) >= MAX_MATCHES:
            break
    return matches


def initialize_index() -> None:
    vector_store.load()
