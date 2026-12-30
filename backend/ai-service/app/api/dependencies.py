import jwt
from fastapi import Depends, HTTPException
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy.orm import Session

from app.core.config import JWT_SIGNER_KEY
from app.database import SessionLocal
from app.schemas.chat import AuthenticatedUser

security = HTTPBearer(auto_error=False)


def database_session():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


def authenticated_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(security),
) -> AuthenticatedUser:
    if credentials is None:
        raise HTTPException(status_code=401, detail="Authentication is required")
    if not JWT_SIGNER_KEY:
        raise HTTPException(status_code=503, detail="JWT_SIGNER_KEY is not configured")
    try:
        claims = jwt.decode(
            credentials.credentials,
            JWT_SIGNER_KEY,
            algorithms=["HS256"],
            options={"verify_aud": False},
        )
    except jwt.InvalidTokenError as exc:
        raise HTTPException(status_code=401, detail="Invalid access token") from exc
    user_id = claims.get("userId")
    scope = claims.get("scope")
    if not isinstance(user_id, str) or not user_id.strip():
        raise HTTPException(status_code=401, detail="Authenticated user id is missing")
    return AuthenticatedUser(
        user_id=user_id,
        scope=scope if isinstance(scope, str) else "",
        token=credentials.credentials,
    )
