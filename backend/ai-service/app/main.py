from fastapi import FastAPI

from app.api.routes.ai import router as ai_router
from app.api.routes.conversations import router as conversations_router
from app.database import initialize_database
from app.services.gemini_service import close_client
from app.services.rag_service import initialize_index

app = FastAPI(title="E-Learning AI")
app.include_router(ai_router)
app.include_router(conversations_router)


@app.on_event("startup")
def startup() -> None:
    initialize_database()
    initialize_index()


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}


@app.on_event("shutdown")
def shutdown() -> None:
    close_client()
