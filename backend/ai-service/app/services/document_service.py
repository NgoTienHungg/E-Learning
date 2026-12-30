import io
import re
from pathlib import Path

from fastapi import HTTPException
from docx import Document as WordDocument
from langchain_experimental.text_splitter import SemanticChunker
from pypdf import PdfReader

from app.core.config import CHUNK_OVERLAP, CHUNK_SIZE
from app.services.gemini_service import GeminiEmbeddings, gemini_error


def load_text(filename: str, data: bytes) -> str:
    suffix = Path(filename).suffix.lower()
    if suffix == ".txt":
        return data.decode("utf-8-sig")
    if suffix == ".pdf":
        reader = PdfReader(io.BytesIO(data))
        return "\n".join(page.extract_text() or "" for page in reader.pages)
    if suffix == ".docx":
        document = WordDocument(io.BytesIO(data))
        return "\n".join(paragraph.text for paragraph in document.paragraphs)
    raise HTTPException(status_code=415, detail="Only PDF, DOCX and TXT files are supported")


def split_text(text: str) -> list[str]:
    normalized = re.sub(r"[ \t]+", " ", text.replace("\r\n", "\n")).strip()
    if not normalized:
        return []
    segments = re.split(r"(?<=[.!?。！？])\s+|\n+", normalized)
    result: list[str] = []
    current = ""
    for segment in segments:
        segment = segment.strip()
        if not segment:
            continue
        while len(segment) > CHUNK_SIZE:
            if current:
                result.append(current)
                current = ""
            result.append(segment[:CHUNK_SIZE].strip())
            segment = segment[CHUNK_SIZE - CHUNK_OVERLAP :].strip()
        if current and len(current) + len(segment) + 1 > CHUNK_SIZE:
            result.append(current)
            current = current[-CHUNK_OVERLAP:] + " " + segment
        else:
            current = (current + " " + segment).strip()
    if current:
        result.append(current)
    return result


def semantic_split(text: str) -> list[str]:
    if not text.strip():
        return []
    chunker = SemanticChunker(
        embeddings=GeminiEmbeddings(),
        breakpoint_threshold_type="percentile",
        breakpoint_threshold_amount=85,
    )
    try:
        semantic_documents = chunker.create_documents([text])
    except HTTPException:
        raise
    except Exception as exc:
        raise gemini_error(exc) from exc
    return [
        chunk
        for document in semantic_documents
        for chunk in split_text(document.page_content)
    ]
