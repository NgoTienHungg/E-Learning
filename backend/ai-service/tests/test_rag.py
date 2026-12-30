import unittest
from types import SimpleNamespace
from unittest.mock import patch

from fastapi import HTTPException

from app.core.config import CHUNK_OVERLAP, CHUNK_SIZE
from app.services.document_service import load_text, semantic_split, split_text
from app.services.rag_service import (
    document_object_name,
    sync_course_documents,
    sync_published_courses,
)
from app.services.role_prompt_service import ai_capabilities, role_name, role_prompt
from app.schemas.chat import AuthenticatedUser


class RagChunkingTests(unittest.TestCase):
    def test_long_text_is_split_with_overlap(self):
        source = "x" * (CHUNK_SIZE * 2)

        chunks = split_text(source)

        self.assertGreater(len(chunks), 1)
        self.assertTrue(all(len(chunk) <= CHUNK_SIZE for chunk in chunks))
        self.assertEqual(chunks[0][-CHUNK_OVERLAP:], chunks[1][:CHUNK_OVERLAP])

    def test_empty_text_does_not_create_chunks(self):
        self.assertEqual([], split_text(" \n\t "))

    @patch("app.services.document_service.SemanticChunker")
    def test_ingestion_uses_semantic_chunks_before_size_capping(self, chunker_class):
        chunker_class.return_value.create_documents.return_value = [
            SimpleNamespace(page_content="First idea. Second idea.")
        ]

        chunks = semantic_split("Original source text.")

        chunker_class.assert_called_once()
        self.assertEqual(["First idea. Second idea."], chunks)

    def test_txt_loader_decodes_utf8_bom(self):
        text = load_text(
            "lesson.txt",
            b"\xef\xbb\xbfT\xc3\xa0i li\xe1\xbb\x87u h\xe1\xbb\x8dc t\xe1\xba\xadp",
        )
        self.assertEqual("Tài liệu học tập", text)

    def test_document_url_resolves_minio_object_key(self):
        object_name = document_object_name(
            "https://storage.example/elearning/documents/lesson.pdf?signature=temporary"
        )

        self.assertEqual("documents/lesson.pdf", object_name)

    def test_document_url_rejects_unrecognized_bucket(self):
        with self.assertRaises(HTTPException):
            document_object_name("https://example.com/documents/lesson.pdf")

    def test_role_prompts_are_separated_by_scope(self):
        teacher = AuthenticatedUser(user_id="teacher-1", scope="ROLE_TEACHER", token="token")
        admin = AuthenticatedUser(user_id="admin-1", scope="ROLE_ADMIN", token="token")

        teacher_prompt = role_prompt(teacher)
        admin_prompt = role_prompt(admin)

        self.assertIn("PHẠM VI GIẢNG VIÊN", teacher_prompt)
        self.assertIn("Chỉ phân tích khóa học thuộc giáo viên", teacher_prompt)
        self.assertIn("PHẠM VI QUẢN TRỊ VIÊN", admin_prompt)
        self.assertNotIn("PHẠM VI GIẢNG VIÊN", admin_prompt)

    def test_ai_capabilities_match_normalized_roles(self):
        self.assertEqual("TEACHER", role_name("ROLE_TEACHER"))
        self.assertEqual("ADMIN", role_name("ADMIN"))
        self.assertEqual("STUDENT", role_name("ROLE_USER"))
        self.assertEqual("Giảng viên", ai_capabilities("ROLE_TEACHER")["label"])
        self.assertEqual("Quản trị viên", ai_capabilities("ROLE_ADMIN")["label"])

    @patch("app.services.rag_service.vector_store.source_ids_for_course")
    @patch("app.services.rag_service.vector_store.update_source_metadata")
    @patch("app.services.rag_service.vector_store.source_is_current", return_value=True)
    @patch("app.services.rag_service.download_course_document")
    @patch("app.services.rag_service.course_api_get")
    @patch("app.services.rag_service.authorized_course")
    def test_sync_skips_downloading_unchanged_document(
        self,
        authorized_course,
        course_api_get,
        download_course_document,
        source_is_current,
        update_source_metadata,
        source_ids_for_course,
    ):
        user = AuthenticatedUser(user_id="teacher-1", scope="ROLE_TEACHER", token="token")
        authorized_course.return_value = {
            "title": "Course",
            "teacherId": "teacher-1",
            "isFree": False,
        }
        course_api_get.return_value = {
            "chapters": [
                {
                    "lessons": [
                        {
                            "id": "lesson-1",
                            "title": "Lesson",
                            "documentUrl": "elearning/docs/lesson.pdf",
                        }
                    ]
                }
            ]
        }
        source_ids_for_course.return_value = {"course-1:lesson-1"}

        result = sync_course_documents("course-1", user)

        self.assertEqual(1, result["documentsSkipped"])
        self.assertEqual(0, result["documentsIndexed"])
        download_course_document.assert_not_called()
        source_is_current.assert_called_once_with(
            "course-1:lesson-1", "docs/lesson.pdf"
        )

    @patch("app.services.rag_service.sync_course_documents")
    @patch("app.services.rag_service.course_api_get")
    def test_admin_backfill_syncs_published_courses(self, course_api_get, sync_course):
        user = AuthenticatedUser(user_id="admin-1", scope="ROLE_ADMIN", token="token")
        course_api_get.return_value = [{"id": "course-1"}, {"id": "course-2"}]
        sync_course.side_effect = [
            {
                "documentsFound": 1,
                "documentsIndexed": 1,
                "documentsSkipped": 0,
                "chunksIndexed": 2,
            },
            {
                "documentsFound": 1,
                "documentsIndexed": 0,
                "documentsSkipped": 1,
                "chunksIndexed": 0,
            },
        ]

        result = sync_published_courses(user)

        self.assertEqual(2, result["coursesProcessed"])
        self.assertEqual(1, result["documentsIndexed"])
        self.assertEqual(1, result["documentsSkipped"])
        self.assertEqual(2, result["chunksIndexed"])
        course_api_get.assert_called_once_with(
            "/api/v1/courses/admin?status=PUBLISHED&page=0&size=100",
            "token",
        )
        self.assertEqual(2, sync_course.call_count)


if __name__ == "__main__":
    unittest.main()
