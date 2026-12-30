import json
import os
import threading
from typing import Any

import faiss
import numpy as np

from app.core.config import (
    EMBEDDING_DIMENSIONS,
    EMBEDDING_MODEL,
    INDEX_DIR,
    INDEX_FILE,
    METADATA_FILE,
)

lock = threading.RLock()
chunks: list[dict[str, Any]] = []
index = faiss.IndexFlatIP(EMBEDDING_DIMENSIONS)


def persist() -> None:
    INDEX_DIR.mkdir(parents=True, exist_ok=True)
    temporary_metadata = METADATA_FILE.with_suffix(".json.tmp")
    temporary_index = INDEX_FILE.with_suffix(".faiss.tmp")
    with temporary_metadata.open("w", encoding="utf-8") as file:
        json.dump(
            {
                "embeddingModel": EMBEDDING_MODEL,
                "dimensions": EMBEDDING_DIMENSIONS,
                "chunks": chunks,
            },
            file,
            ensure_ascii=False,
        )
    faiss.write_index(index, str(temporary_index))
    os.replace(temporary_metadata, METADATA_FILE)
    os.replace(temporary_index, INDEX_FILE)


def load() -> None:
    global chunks, index
    if not METADATA_FILE.exists() and not INDEX_FILE.exists():
        return
    if not METADATA_FILE.exists() or not INDEX_FILE.exists():
        raise RuntimeError("RAG index files are incomplete")
    with METADATA_FILE.open(encoding="utf-8") as file:
        manifest = json.load(file)
    if not isinstance(manifest, dict):
        raise RuntimeError("RAG index manifest is invalid")
    if (
        manifest.get("embeddingModel") != EMBEDDING_MODEL
        or manifest.get("dimensions") != EMBEDDING_DIMENSIONS
    ):
        raise RuntimeError("RAG index model configuration changed; reindex documents")
    loaded_chunks = manifest.get("chunks")
    if not isinstance(loaded_chunks, list):
        raise RuntimeError("RAG chunk metadata is invalid")
    loaded_index = faiss.read_index(str(INDEX_FILE))
    if loaded_index.ntotal != len(loaded_chunks) or loaded_index.d != EMBEDDING_DIMENSIONS:
        raise RuntimeError("RAG index and metadata do not match")
    chunks = loaded_chunks
    index = loaded_index


def replace_source(
    source_id: str,
    new_chunks: list[dict[str, Any]],
    vectors: np.ndarray,
) -> None:
    global chunks, index
    with lock:
        retained_positions = [
            position
            for position, item in enumerate(chunks)
            if item["metadata"]["sourceId"] != source_id
        ]
        if index.ntotal:
            retained_vectors = index.reconstruct_n(0, index.ntotal)[retained_positions]
        else:
            retained_vectors = np.empty((0, EMBEDDING_DIMENSIONS), dtype=np.float32)
        chunks = [chunks[position] for position in retained_positions]
        chunks.extend(new_chunks)
        all_vectors = np.concatenate((retained_vectors, vectors), axis=0)
        index = faiss.IndexFlatIP(EMBEDDING_DIMENSIONS)
        index.add(all_vectors)
        persist()


def source_is_current(source_id: str, document_object: str) -> bool:
    with lock:
        source_chunks = [
            item for item in chunks if item["metadata"].get("sourceId") == source_id
        ]
        return bool(source_chunks) and all(
            item["metadata"].get("documentObject") == document_object
            for item in source_chunks
        )


def update_source_metadata(source_id: str, metadata: dict[str, Any]) -> None:
    with lock:
        changed = False
        for item in chunks:
            if item["metadata"].get("sourceId") != source_id:
                continue
            for key, value in metadata.items():
                if item["metadata"].get(key) != value:
                    item["metadata"][key] = value
                    changed = True
        if changed:
            persist()


def source_ids_for_course(course_id: str) -> set[str]:
    with lock:
        return {
            item["metadata"]["sourceId"]
            for item in chunks
            if item["metadata"].get("courseId") == course_id
            and isinstance(item["metadata"].get("sourceId"), str)
        }


def remove_source(source_id: str) -> int:
    global chunks, index
    with lock:
        retained_positions = [
            position
            for position, item in enumerate(chunks)
            if item["metadata"].get("sourceId") != source_id
        ]
        removed_count = len(chunks) - len(retained_positions)
        if not removed_count:
            return 0
        retained_vectors = (
            index.reconstruct_n(0, index.ntotal)[retained_positions]
            if index.ntotal
            else np.empty((0, EMBEDDING_DIMENSIONS), dtype=np.float32)
        )
        chunks = [chunks[position] for position in retained_positions]
        index = faiss.IndexFlatIP(EMBEDDING_DIMENSIONS)
        if retained_positions:
            index.add(retained_vectors)
        persist()
        return removed_count


def search(query_vector: np.ndarray, limit: int) -> list[tuple[float, dict[str, Any]]]:
    with lock:
        if index.ntotal == 0:
            return []
        scores, positions = index.search(query_vector, min(limit, index.ntotal))
        return [
            (float(score), chunks[int(position)])
            for score, position in zip(scores[0], positions[0], strict=True)
            if position >= 0
        ]


def has_vectors() -> bool:
    with lock:
        return index.ntotal > 0
