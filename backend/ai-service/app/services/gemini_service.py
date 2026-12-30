import logging
import os

import faiss
import numpy as np
from fastapi import HTTPException
from google import genai
from google.genai import types
from langchain_core.embeddings import Embeddings

from app.core.config import EMBEDDING_DIMENSIONS, EMBEDDING_MODEL

logger = logging.getLogger(__name__)
client: genai.Client | None = None


def get_client() -> genai.Client:
    global client
    if client is None:
        api_key = os.getenv("GEMINI_API_KEY", "").strip()
        if not api_key:
            raise HTTPException(status_code=503, detail="GEMINI_API_KEY is not configured")
        client = genai.Client(api_key=api_key)
    return client


def gemini_error(exc: Exception) -> HTTPException:
    message = str(exc).lower()
    logger.exception("Gemini request failed")
    if any(term in message for term in ("429", "resource_exhausted", "quota")):
        return HTTPException(status_code=429, detail="Gemini quota/rate limit exceeded")
    if any(term in message for term in ("api_key_invalid", "invalid api key", "401", "403")):
        return HTTPException(status_code=401, detail="Gemini API key is invalid")
    if any(term in message for term in ("connect", "timeout", "unknownhost")):
        return HTTPException(status_code=502, detail="Unable to connect to Gemini")
    return HTTPException(status_code=502, detail="Gemini request failed")


def embed(texts: list[str], task_type: str) -> np.ndarray:
    vectors: list[list[float]] = []
    for start in range(0, len(texts), 50):
        try:
            response = get_client().models.embed_content(
                model=EMBEDDING_MODEL,
                contents=texts[start : start + 50],
                config=types.EmbedContentConfig(
                    task_type=task_type,
                    output_dimensionality=EMBEDDING_DIMENSIONS,
                ),
            )
        except HTTPException:
            raise
        except Exception as exc:
            raise gemini_error(exc) from exc
        if not response.embeddings:
            raise HTTPException(status_code=502, detail="Gemini returned no embeddings")
        vectors.extend(embedding.values for embedding in response.embeddings)

    matrix = np.asarray(vectors, dtype=np.float32)
    if matrix.shape != (len(texts), EMBEDDING_DIMENSIONS):
        raise HTTPException(status_code=502, detail="Gemini returned unexpected embedding dimensions")
    faiss.normalize_L2(matrix)
    return matrix


class GeminiEmbeddings(Embeddings):
    def embed_documents(self, texts: list[str]) -> list[list[float]]:
        return embed(texts, "RETRIEVAL_DOCUMENT").tolist()

    def embed_query(self, text: str) -> list[float]:
        return embed([text], "QUESTION_ANSWERING")[0].tolist()


def close_client() -> None:
    if client is not None:
        client.close()
