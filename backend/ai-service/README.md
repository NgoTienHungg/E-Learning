# AI service

FastAPI service for authenticated course-document ingestion, RAG retrieval, and chat.

## Code layout

- `app/api/`: HTTP routes and request dependencies (authentication and database sessions).
- `app/core/`: shared runtime configuration and the assistant's base prompt.
- `app/schemas/`: API request and authenticated-user models.
- `app/services/`: document extraction/chunking, Gemini integration, RAG orchestration, and chat logic.
- `app/repositories/`: FAISS vector-index persistence and search.
- `app/database.py`: SQLAlchemy conversation/message models and database setup.
- `tests/`: focused service tests.

## RAG flow

1. Teacher/admin attaches a document to a lesson or publishes a course. Course service triggers a sync after the lesson change.
2. The service extracts PDF/DOCX/TXT text, creates semantic chunks, and requests Gemini document embeddings.
3. FAISS stores normalized vectors; chunk text and course/lesson metadata are persisted alongside the index.
4. On chat, Gemini embeds the user query and FAISS returns similar chunks.
5. Course publication and user enrollment/access are checked before selected chunks are added to the prompt.
6. Gemini generates the response, which is returned (or streamed) and stored with the conversation.

FAISS is used here as a local vector index persisted under `RAG_INDEX_DIR`; it is not a separate vector-database server.

## Sync behavior

- `POST /api/v1/ai/knowledge/sync/{course_id}` syncs one published course.
- `POST /api/v1/ai/knowledge/sync/published` backfills published courses the caller can manage (teacher-owned courses or all courses for admins).
- Lesson document changes and course publication trigger the single-course sync from course-service.
- Sync compares the MinIO object identity stored with each indexed lesson. Unchanged objects are not downloaded or embedded again; changed or newly attached objects replace that lesson's vectors.
- Removing a lesson document or deleting a lesson removes its old vectors on the next course sync.
- This is retrieval-augmented generation, not model training.
