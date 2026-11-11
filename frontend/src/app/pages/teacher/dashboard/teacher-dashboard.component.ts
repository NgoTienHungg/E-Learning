import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { CourseService } from '../../../core/course.service';
import { MediaService } from '../../../core/media.service';
import {
  Chapter,
  Course,
  CourseLevel,
  CreateChapterRequest,
  CreateCourseRequest,
  CreateLessonRequest,
  LessonType,
  PublishStatus
} from '../../../core/course.models';

@Component({
  selector: 'app-teacher-dashboard',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './teacher-dashboard.component.html',
  styleUrl: './teacher-dashboard.component.css'
})
export class TeacherDashboardComponent implements OnInit {
  private readonly courseService = inject(CourseService);
  private readonly mediaService = inject(MediaService);

  courses: Course[] = [];
  loading = true;
  error = '';
  toastMessage = '';

  // Course Modal state
  courseModalOpen = false;
  editingCourseId: string | null = null;
  savingCourse = false;
  courseForm: CreateCourseRequest = {
    title: '',
    description: '',
    level: 'BEGINNER',
    isFree: true,
    price: 0,
    tags: [],
    thumbnailUrl: '',
    allowSeeking: true
  };
  tagsInput = '';

  // Thumbnail upload from machine
  thumbnailFile: File | null = null;
  thumbnailPreview: string | null = null;
  uploadingThumbnail = false;
  manualThumbnailInput = false;

  // Curriculum Editor Modal state
  curriculumModalOpen = false;
  selectedCourse: Course | null = null;
  chapters: Chapter[] = [];
  loadingCurriculum = false;

  // New chapter form
  newChapterTitle = '';
  addingChapter = false;

  // New lesson form
  activeChapterForLesson: string | null = null;
  newLesson: CreateLessonRequest = {
    title: '',
    type: 'VIDEO',
    videoUrl: '',
    documentUrl: '',
    duration: 0,
    orderIndex: 1,
    isPreview: false,
    allowSeeking: true
  };
  addingLesson = false;

  // Video file upload from machine & auto duration detection
  selectedVideoFile: File | null = null;
  videoFileName = '';
  videoFileSizeMB = '';
  videoDurationFormatted = '';
  detectingDuration = false;
  uploadingVideo = false;
  uploadingProgressText = '';

  // Existing lesson upload video state
  uploadingLessonId: string | null = null;

  ngOnInit(): void {
    this.loadCourses();
  }

  loadCourses(): void {
    this.loading = true;
    this.error = '';

    this.courseService.getTeacherCourses(0, 50).subscribe({
      next: res => {
        this.courses = res.courses;
        this.loading = false;
      },
      error: () => {
        this.error = 'Không thể tải danh sách khóa học. Vui lòng thử lại.';
        this.loading = false;
      }
    });
  }

  // --- Course Creation & Update ---
  openCreateCourseModal(): void {
    this.editingCourseId = null;
    this.courseForm = {
      title: '',
      description: '',
      level: 'BEGINNER',
      isFree: true,
      price: 0,
      tags: [],
      thumbnailUrl: '',
      allowSeeking: true
    };
    this.tagsInput = '';
    this.thumbnailFile = null;
    this.thumbnailPreview = null;
    this.manualThumbnailInput = false;
    this.courseModalOpen = true;
  }

  openEditCourseModal(course: Course): void {
    this.editingCourseId = course.id;
    this.courseForm = {
      title: course.title,
      description: course.description,
      level: course.level,
      isFree: course.isFree,
      price: course.price,
      tags: course.tags || [],
      thumbnailUrl: course.thumbnailUrl || '',
      allowSeeking: course.allowSeeking
    };
    this.tagsInput = (course.tags || []).join(', ');
    this.thumbnailFile = null;
    this.thumbnailPreview = course.thumbnailUrl || null;
    this.manualThumbnailInput = false;
    this.courseModalOpen = true;
  }

  closeCourseModal(): void {
    this.courseModalOpen = false;
  }

  // Thumbnail file selection & MinIO upload
  onThumbnailSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;

    this.thumbnailFile = file;
    this.thumbnailPreview = URL.createObjectURL(file);
    this.uploadingThumbnail = true;

    this.mediaService.uploadFile(file, 'courses').subscribe({
      next: res => {
        this.uploadingThumbnail = false;
        // Set presigned URL or direct URL
        this.courseForm.thumbnailUrl = res.url || res.fileName || '';
        this.showToast('Ảnh đại diện đã được lưu thành công.');
      },
      error: () => {
        this.uploadingThumbnail = false;
        this.showToast('Không thể tải ảnh. Vui lòng thử lại.');
      }
    });
  }

  removeThumbnail(): void {
    this.thumbnailFile = null;
    this.thumbnailPreview = null;
    this.courseForm.thumbnailUrl = '';
  }

  saveCourse(): void {
    if (!this.courseForm.title.trim() || this.savingCourse) return;

    if (!this.courseForm.isFree && (!this.courseForm.price || this.courseForm.price <= 0)) {
      this.showToast('Khóa học trả phí phải có học phí lớn hơn 0 VNĐ.');
      return;
    }
    this.savingCourse = true;

    // Process tags
    this.courseForm.tags = this.tagsInput
      .split(',')
      .map(t => t.trim())
      .filter(t => t.length > 0);

    if (this.courseForm.isFree) {
      this.courseForm.price = 0;
    }

    if (this.editingCourseId) {
      this.courseService.updateCourse(this.editingCourseId, this.courseForm).subscribe({
        next: updated => {
          const index = this.courses.findIndex(c => c.id === updated.id);
          if (index !== -1) this.courses[index] = updated;
          this.savingCourse = false;
          this.closeCourseModal();
          this.showToast('Đã cập nhật thông tin khóa học thành công.');
        },
        error: (err: any) => {
          this.savingCourse = false;
          const msg = err?.error?.message || 'Lỗi khi cập nhật khóa học. Vui lòng kiểm tra lại thông tin.';
          this.showToast(msg);
        }
      });
    } else {
      this.courseService.createCourse(this.courseForm).subscribe({
        next: created => {
          this.courses.unshift(created);
          this.savingCourse = false;
          this.closeCourseModal();
          this.showToast('Khóa học mới đã được tạo thành công.');
        },
        error: (err: any) => {
          this.savingCourse = false;
          const msg = err?.error?.message || 'Lỗi khi tạo khóa học. Vui lòng kiểm tra lại thông tin.';
          this.showToast(msg);
        }
      });
    }
  }

  togglePublishStatus(course: Course): void {
    const nextStatus: PublishStatus = course.publishStatus === 'PUBLISHED' ? 'DRAFT' : 'PUBLISHED';
    this.courseService.publishCourse(course.id, nextStatus).subscribe({
      next: updated => {
        course.publishStatus = updated.publishStatus;
        this.showToast(`Khóa học đã chuyển sang trạng thái: ${updated.publishStatus}`);
      },
      error: () => {
        this.showToast('Lỗi thay đổi trạng thái phát hành khóa học.');
      }
    });
  }

  deleteCourse(courseId: string): void {
    if (!confirm('Bạn có chắc chắn muốn xóa khóa học này? Thao tác này không thể hoàn tác.')) return;

    this.courseService.deleteCourse(courseId).subscribe({
      next: () => {
        this.courses = this.courses.filter(c => c.id !== courseId);
        this.showToast('Đã xóa khóa học thành công.');
      },
      error: () => {
        this.showToast('Không thể xóa khóa học.');
      }
    });
  }

  // --- Curriculum Management ---
  openCurriculumEditor(course: Course): void {
    this.selectedCourse = course;
    this.curriculumModalOpen = true;
    this.loadingCurriculum = true;
    this.activeChapterForLesson = null;
    this.resetLessonForm();

    this.courseService.getCurriculum(course.id).subscribe({
      next: curr => {
        this.chapters = curr.chapters || [];
        this.loadingCurriculum = false;
      },
      error: () => {
        this.chapters = [];
        this.loadingCurriculum = false;
      }
    });
  }

  closeCurriculumModal(): void {
    this.curriculumModalOpen = false;
    this.selectedCourse = null;
    this.resetLessonForm();
  }

  addChapter(): void {
    if (!this.selectedCourse || !this.newChapterTitle.trim() || this.addingChapter) return;
    this.addingChapter = true;

    const payload: CreateChapterRequest = {
      title: this.newChapterTitle.trim(),
      orderIndex: this.chapters.length + 1
    };

    this.courseService.createChapter(this.selectedCourse.id, payload).subscribe({
      next: created => {
        created.lessons = [];
        this.chapters.push(created);
        this.newChapterTitle = '';
        this.addingChapter = false;
        this.showToast('Đã thêm chương học mới.');
      },
      error: () => {
        this.addingChapter = false;
        this.showToast('Lỗi khi thêm chương học.');
      }
    });
  }

  deleteChapter(chapterId: string): void {
    if (!confirm('Xóa chương này sẽ xóa tất cả các bài học bên trong. Bạn có chắc chắn?')) return;

    this.courseService.deleteChapter(chapterId).subscribe({
      next: () => {
        this.chapters = this.chapters.filter(ch => ch.id !== chapterId);
        this.showToast('Đã xóa chương học.');
      },
      error: () => {
        this.showToast('Không thể xóa chương học.');
      }
    });
  }

  openAddLessonForm(chapterId: string): void {
    this.activeChapterForLesson = chapterId;
    this.resetLessonForm();
    const targetChapter = this.chapters.find(ch => ch.id === chapterId);
    this.newLesson.orderIndex = (targetChapter?.lessons?.length || 0) + 1;
  }

  cancelAddLesson(): void {
    this.activeChapterForLesson = null;
    this.resetLessonForm();
  }

  private resetLessonForm(): void {
    this.newLesson = {
      title: '',
      type: 'VIDEO',
      videoUrl: '',
      documentUrl: '',
      duration: 0,
      orderIndex: 1,
      isPreview: false,
      allowSeeking: true
    };
    this.selectedVideoFile = null;
    this.videoFileName = '';
    this.videoFileSizeMB = '';
    this.videoDurationFormatted = '';
    this.detectingDuration = false;
    this.uploadingVideo = false;
    this.uploadingProgressText = '';
  }

  // Handle video file selected from user machine & calculate real duration
  onVideoFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;

    this.selectedVideoFile = file;
    this.videoFileName = file.name;
    this.videoFileSizeMB = (file.size / (1024 * 1024)).toFixed(1) + ' MB';
    this.detectingDuration = true;
    this.videoDurationFormatted = 'Đang tự động đo thời lượng video...';

    // Measure video duration dynamically using HTML5 Video object
    const tempVideo = document.createElement('video');
    tempVideo.preload = 'metadata';
    tempVideo.onloadedmetadata = () => {
      window.URL.revokeObjectURL(tempVideo.src);
      const totalSeconds = Math.round(tempVideo.duration);
      this.newLesson.duration = totalSeconds;
      this.detectingDuration = false;

      const mins = Math.floor(totalSeconds / 60);
      const secs = totalSeconds % 60;
      this.videoDurationFormatted = `${mins} phút ${secs.toString().padStart(2, '0')} giây (${totalSeconds}s)`;
    };

    tempVideo.onerror = () => {
      this.detectingDuration = false;
      this.videoDurationFormatted = 'Không thể đọc thời lượng tự động (định dạng không hỗ trợ xem trước)';
      if (!this.newLesson.duration) {
        this.newLesson.duration = 60; // fallback minimal duration
      }
    };

    tempVideo.src = URL.createObjectURL(file);
  }

  removeSelectedVideo(): void {
    this.selectedVideoFile = null;
    this.videoFileName = '';
    this.videoFileSizeMB = '';
    this.videoDurationFormatted = '';
    this.newLesson.duration = 0;
  }

  saveLesson(chapterId: string): void {
    if (!this.newLesson.title.trim() || this.addingLesson) return;
    this.addingLesson = true;

    // Step 1: Create lesson in course-service
    this.courseService.createLesson(chapterId, this.newLesson).subscribe({
      next: created => {
        const targetChapter = this.chapters.find(ch => ch.id === chapterId);
        if (targetChapter) {
          if (!targetChapter.lessons) targetChapter.lessons = [];
          targetChapter.lessons.push(created);
        }

        // Step 2: If user chose a video file, upload to media-service with lessonId
        if (this.selectedVideoFile && this.newLesson.type === 'VIDEO') {
          this.uploadVideoForLesson(created.id, this.selectedVideoFile, targetChapter);
        } else {
          this.addingLesson = false;
          this.activeChapterForLesson = null;
          this.resetLessonForm();
          this.showToast('Đã tạo bài học mới thành công.');
        }
      },
      error: () => {
        this.addingLesson = false;
        this.showToast('Lỗi khi tạo bài học. Vui lòng kiểm tra lại thông tin.');
      }
    });
  }

  // Upload video file to media-service, Kafka triggers worker HLS transcode (10s segments)
  private uploadVideoForLesson(lessonId: string, file: File, chapterRef?: Chapter): void {
    this.uploadingVideo = true;
    this.uploadingProgressText = 'Đang tải video lên';

    this.mediaService.uploadVideo(file, lessonId).subscribe({
      next: mediaRes => {
        this.uploadingVideo = false;
        this.addingLesson = false;
        this.activeChapterForLesson = null;
        this.resetLessonForm();

        // Update local lesson videoUrl indicator
        if (chapterRef && chapterRef.lessons) {
          const l = chapterRef.lessons.find(item => item.id === lessonId);
          if (l) {
            l.videoUrl = mediaRes.hlsMasterPath || `lesson/hls/${mediaRes.id}/master.m3u8`;
          }
        }

        this.showToast('PROCESSING');
      },
      error: () => {
        this.uploadingVideo = false;
        this.addingLesson = false;
        this.showToast('Tải video thất bại.');
      }
    });
  }

  // Upload video for existing lesson
  triggerUploadForExistingLesson(lessonId: string, event: Event, chapter: Chapter): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;

    this.uploadingLessonId = lessonId;
    this.showToast('UPLOADING');

    this.mediaService.uploadVideo(file, lessonId).subscribe({
      next: mediaRes => {
        this.uploadingLessonId = null;
        input.value = '';
        const l = chapter.lessons.find(item => item.id === lessonId);
        if (l) {
          l.videoUrl = mediaRes.hlsMasterPath || `lesson/hls/${mediaRes.id}/master.m3u8`;
        }
        this.showToast('Đang tải video lên.');
      },
      error: () => {
        this.uploadingLessonId = null;
        input.value = '';
        this.showToast('Lỗi tải video.');
      }
    });
  }

  deleteLesson(chapterId: string, lessonId: string): void {
    if (!confirm('Bạn có chắc chắn muốn xóa bài học này?')) return;

    this.courseService.deleteLesson(lessonId).subscribe({
      next: () => {
        const targetChapter = this.chapters.find(ch => ch.id === chapterId);
        if (targetChapter && targetChapter.lessons) {
          targetChapter.lessons = targetChapter.lessons.filter(l => l.id !== lessonId);
        }
        this.showToast('Đã xóa bài học.');
      },
      error: () => {
        this.showToast('Không thể xóa bài học.');
      }
    });
  }

  showToast(msg: string): void {
    this.toastMessage = msg;
    setTimeout(() => {
      this.toastMessage = '';
    }, 4500);
  }

  publishedCount(): number {
    return this.courses.filter(c => c.publishStatus === 'PUBLISHED').length;
  }

  draftCount(): number {
    return this.courses.filter(c => c.publishStatus === 'DRAFT').length;
  }
}
