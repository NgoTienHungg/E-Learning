import logging
from datetime import date

import httpx

from app.core.config import AUTH_SERVICE_URL, COURSE_SERVICE_URL, PAYMENT_SERVICE_URL
from app.schemas.chat import AuthenticatedUser
from app.services.role_prompt_service import role_name

logger = logging.getLogger(__name__)

CONTEXT_KEYWORDS = (
    "khóa học",
    "học viên",
    "sinh viên",
    "người dùng",
    "doanh thu",
    "ghi danh",
    "tiến độ",
    "tổng quan",
    "thống kê",
    "course",
    "student",
    "revenue",
    "enrollment",
    "progress",
)


def should_load_context(message: str) -> bool:
    text = message.lower()
    return any(keyword in text for keyword in CONTEXT_KEYWORDS)


def _get_json(base_url: str, path: str, token: str) -> dict | list | None:
    try:
        response = httpx.get(
            f"{base_url}{path}",
            headers={"Authorization": f"Bearer {token}"},
            timeout=10.0,
        )
    except httpx.HTTPError as exc:
        logger.warning("Role context service request failed: %s%s", base_url, path)
        return None
    if response.status_code != 200:
        logger.warning(
            "Role context service returned status %s for %s%s",
            response.status_code,
            base_url,
            path,
        )
        return None
    try:
        payload = response.json()
    except ValueError:
        return None
    if isinstance(payload, dict) and "data" in payload:
        return payload["data"]
    return payload


def _item_list(payload: dict | list | None) -> list:
    if isinstance(payload, list):
        return payload
    if not isinstance(payload, dict):
        return []
    for key in ("content", "items", "courses", "users"):
        value = payload.get(key)
        if isinstance(value, list):
            return value
    return []


def _course_summary(payload: dict | list | None) -> dict:
    items = _item_list(payload)
    summaries = []
    for item in items[:30]:
        if not isinstance(item, dict):
            continue
        summaries.append({
            "id": item.get("id"),
            "title": item.get("title"),
            "publishStatus": item.get("publishStatus"),
            "level": item.get("level"),
            "isFree": item.get("isFree"),
        })
    return {
        "count": len(items),
        "items": summaries,
    }


def _user_summary(payload: dict | list | None) -> dict:
    items = _item_list(payload)
    summaries = []
    role_counts: dict[str, int] = {}
    status_counts: dict[str, int] = {}
    for item in items[:30]:
        if not isinstance(item, dict):
            continue
        role = str(item.get("role") or item.get("scope") or "UNKNOWN")
        status = str(item.get("accountStatus") or item.get("status") or "UNKNOWN")
        role_counts[role] = role_counts.get(role, 0) + 1
        status_counts[status] = status_counts.get(status, 0) + 1
        summaries.append({
            "id": item.get("id") or item.get("userId"),
            "role": item.get("role") or item.get("scope"),
            "accountStatus": item.get("accountStatus") or item.get("status"),
        })
    return {
        "count": len(items),
        "roleCounts": role_counts,
        "statusCounts": status_counts,
        "sample": summaries[:10],
    }


def build_role_context(message: str, user: AuthenticatedUser) -> dict:
    role = role_name(user.scope)
    if not should_load_context(message):
        return {}

    today = date.today()
    month_start = today.replace(day=1)
    if role == "TEACHER":
        courses = _get_json(
            COURSE_SERVICE_URL,
            "/api/v1/courses/teacher/my-courses?page=0&size=100",
            user.token,
        )
        revenue = _get_json(
            PAYMENT_SERVICE_URL,
            f"/api/v1/payments/reports/teacher/courses"
            f"?from={month_start.isoformat()}&to={today.isoformat()}&page=0&size=100",
            user.token,
        )
        return {
            "scope": "TEACHER",
            "period": {"from": month_start.isoformat(), "to": today.isoformat()},
            "courses": _course_summary(courses),
            "revenue": revenue,
        }

    if role == "ADMIN":
        courses = _get_json(
            COURSE_SERVICE_URL,
            "/api/v1/courses/admin?page=0&size=100",
            user.token,
        )
        users = _get_json(
            AUTH_SERVICE_URL,
            "/api/v1/users/admin?page=0&size=100",
            user.token,
        )
        revenue = _get_json(
            PAYMENT_SERVICE_URL,
            f"/api/v1/payments/reports/admin/teachers"
            f"?from={month_start.isoformat()}&to={today.isoformat()}&page=0&size=100",
            user.token,
        )
        return {
            "scope": "ADMIN",
            "period": {"from": month_start.isoformat(), "to": today.isoformat()},
            "courses": _course_summary(courses),
            "users": _user_summary(users),
            "revenue": revenue,
        }

    return {}
