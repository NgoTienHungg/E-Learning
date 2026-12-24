import { Component, OnDestroy, OnInit, inject } from '@angular/core';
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
  Enrollment,
  LessonType,
  QuizQuestion,
  QuizQuestionRequest,
  PublishStatus
} from '../../../core/course.models';

@Component({
  selector: 'app-teacher-dashboard',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './teacher-dashboard.component.html',
  styleUrl: './teacher-dashboard.component.css'
})
export class TeacherDashboardComponent implements OnInit, OnDestroy {
  private readonly courseService = inject(CourseService);
  private readonly mediaService = inject(MediaService);

  courses: Course[] = [];
  search = '';
  status: PublishStatus | '' = '';
  level: CourseLevel | '' = '';
  isFree: boolean | '' = '';
  page = 0;
  readonly pageSize = 10;
  totalPages = 0;
  totalItems = 0;
  loading = true;
  error = '';
  toastMessage = '';

  selectedDocFile: File | null = null;
  selectedDocFileName = '';
  selectedDocFileSize = '';

  processingLessonIds = new Map<string, { mediaId: string; timer?: any }>();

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

  enrollmentModalOpen = false;
  selectedEnrollmentCourse: Course | null = null;
  courseEnrollments: Enrollment[] = [];
  enrollmentPage = 0;
  enrollmentTotalPages = 0;
  enrollmentTotalItems = 0;
  loadingEnrollments = false;
  enrollmentError = '';
  enrollmentSearchTerm = '';
  private enrollmentRequestId = 0;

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
    quizQuestionCount: 10,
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

  activeQuizLessonId: string | null = null;
  quizQuestions: QuizQuestion[] = [];
  loadingQuizQuestions = false;
  importingQuiz = false;
  editingQuizQuestionId: string | null = null;
  showNewQuizQuestionForm = false;
  savingQuizSettings = false;
  quizSettings = { questionCount: 10, durationMinutes: 10 };
  quizDurationMinutes = 10;
  quizQuestionForm: QuizQuestionRequest = this.emptyQuizQuestion();

  ngOnInit(): void {
    this.loadCourses();
  }

  ngOnDestroy(): void {
    for (const item of this.processingLessonIds.values()) {
      if (item.timer) {
        clearInterval(item.timer);
      }
    }
    this.processingLessonIds.clear();
  }

  isLessonProcessing(lessonId: string): boolean {
    return this.processingLessonIds.has(lessonId);
  }

  onDocumentFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;

    this.selectedDocFile = file;
    this.selectedDocFileName = file.name;
    this.selectedDocFileSize = (file.size / (1024 * 1024)).toFixed(2) + ' MB';
    input.value = '';
  }

  removeSelectedDoc(): void {
    this.selectedDocFile = null;
    this.selectedDocFileName = '';
    this.selectedDocFileSize = '';
  }

  loadCourses(page = this.page): void {
    this.loading = true;
    this.error = '';

    this.courseService.getTeacherCourses(
      page, this.pageSize, this.search, this.status, this.level, this.isFree
    ).subscribe({
      next: res => {
        this.courses = res.courses;
        this.page = page;
        this.totalPages = res.totalPages;
        this.totalItems = res.totalItems;
        this.loading = false;
      },
      error: () => {
        this.error = 'Không thể tải danh sách khóa học. Vui lòng thử lại.';
        this.loading = false;
      }
    });
  }

  get hasCourseFilters(): boolean {
    return !!(this.search.trim() || this.status || this.level || this.isFree !== '');
  }

  applyCourseFilters(): void {
    this.page = 0;
    this.loadCourses();
  }

  clearCourseFilters(): void {
    this.search = '';
    this.status = '';
    this.level = '';
    this.isFree = '';
    this.applyCourseFilters();
  }

  changePage(page: number): void {
    if (page < 0 || page >= this.totalPages || page === this.page || this.loading) return;
    this.loadCourses(page);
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
        this.showToast('Đã lưu thumbnail.');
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
        next: () => {
          this.page = 0;
          this.savingCourse = false;
          this.closeCourseModal();
          this.loadCourses(0);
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
      error: (err) => {
        const backendCode: number | undefined = err?.error?.code;
        const backendMsg: string = err?.error?.message || '';
        if (backendCode === 3008) {
          this.showToast(backendMsg || 'Khóa học cần có ít nhất 1 bài học để phát hành.');
        } else {
          this.showToast(backendMsg || 'Lỗi thay đổi trạng thái phát hành khóa học.');
        }
      }
    });
  }

  deleteCourse(courseId: string): void {
    if (!confirm('Bạn có chắc chắn muốn xóa khóa học này? Thao tác này không thể hoàn tác.')) return;

    this.courseService.deleteCourse(courseId).subscribe({
      next: () => {
        if (this.courses.length === 1 && this.page > 0) {
          this.page--;
        }
        this.loadCourses(this.page);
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
    this.activeQuizLessonId = null;
    this.quizQuestions = [];
    this.resetQuizQuestionForm();
    this.showNewQuizQuestionForm = false;
    this.resetLessonForm();
  }

  openCourseEnrollments(course: Course): void {
    this.selectedEnrollmentCourse = course;
    this.enrollmentModalOpen = true;
    this.enrollmentPage = 0;
    this.enrollmentTotalPages = 0;
    this.enrollmentTotalItems = 0;
    this.enrollmentSearchTerm = '';
    this.enrollmentError = '';
    this.loadCourseEnrollments(0);
  }

  closeCourseEnrollments(): void {
    this.enrollmentRequestId++;
    this.enrollmentModalOpen = false;
    this.selectedEnrollmentCourse = null;
    this.courseEnrollments = [];
    this.enrollmentSearchTerm = '';
    this.loadingEnrollments = false;
    this.enrollmentError = '';
  }

  changeEnrollmentPage(page: number): void {
    if (page < 0 || page >= this.enrollmentTotalPages
      || (page === this.enrollmentPage && !this.enrollmentError)
      || this.loadingEnrollments) {
      return;
    }
    this.loadCourseEnrollments(page);
  }

  retryCourseEnrollments(): void {
    this.loadCourseEnrollments(this.enrollmentPage);
  }

  get filteredCourseEnrollments(): Enrollment[] {
    const query = this.enrollmentSearchTerm.trim().toLocaleLowerCase();
    return query
      ? this.courseEnrollments.filter(enrollment => enrollment.studentName?.toLocaleLowerCase().includes(query))
      : this.courseEnrollments;
  }

  enrollmentStatusLabel(status: Enrollment['enrollmentStatus']): string {
    switch (status) {
      case 'ACTIVE': return 'Đang học';
      case 'COMPLETED': return 'Hoàn thành';
      case 'CANCELLED': return 'Đã hủy';
      default: return status;
    }
  }

  private loadCourseEnrollments(page: number): void {
    const course = this.selectedEnrollmentCourse;
    if (!course) return;

    const requestId = ++this.enrollmentRequestId;
    this.loadingEnrollments = true;
    this.enrollmentError = '';
    this.courseEnrollments = [];
    this.courseService.getCourseEnrollments(course.id, page).subscribe({
      next: result => {
        if (requestId !== this.enrollmentRequestId) return;
        this.courseEnrollments = result.enrollments;
        this.enrollmentPage = page;
        this.enrollmentTotalPages = result.totalPages;
        this.enrollmentTotalItems = result.totalItems;
        this.loadingEnrollments = false;
      },
      error: () => {
        if (requestId !== this.enrollmentRequestId) return;
        this.enrollmentError = 'Không thể tải danh sách học viên của khóa học. Vui lòng thử lại.';
        this.loadingEnrollments = false;
      }
    });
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

  onLessonTypeChange(type: LessonType): void {
    if (type !== 'VIDEO') {
      this.newLesson.isPreview = false;
    }
    if (type !== 'QUIZ') {
      this.newLesson.quizQuestionCount = 10;
    }
  }

  private resetLessonForm(): void {
    this.newLesson = {
      title: '',
      type: 'VIDEO',
      videoUrl: '',
      documentUrl: '',
      duration: 0,
      quizQuestionCount: 10,
      orderIndex: 1,
      isPreview: false,
      allowSeeking: this.selectedCourse?.allowSeeking ?? true
    };
    this.selectedVideoFile = null;
    this.selectedDocFile = null;
    this.selectedDocFileName = '';
    this.selectedDocFileSize = '';
    this.videoFileName = '';
    this.videoFileSizeMB = '';
    this.videoDurationFormatted = '';
    this.detectingDuration = false;
    this.uploadingVideo = false;
    this.uploadingProgressText = '';
    this.quizDurationMinutes = 10;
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
    this.selectedDocFile = null;
    this.selectedDocFileName = '';
    this.selectedDocFileSize = '';
    this.videoFileName = '';
    this.videoFileSizeMB = '';
    this.videoDurationFormatted = '';
    this.newLesson.duration = 0;
  }

  saveLesson(chapterId: string): void {
    if (!this.newLesson.title.trim() || this.addingLesson) return;

    if (this.newLesson.type === 'DOCUMENT' && this.selectedDocFile) {
      this.addingLesson = true;
      this.uploadingVideo = true;
      this.uploadingProgressText = 'Đang tải tài liệu lên...';
      this.mediaService.uploadFile(this.selectedDocFile, 'documents').subscribe({
        next: mediaRes => {
          this.newLesson.documentUrl = mediaRes.url || '';
          this.uploadingVideo = false;
          this.executeCreateLesson(chapterId);
        },
        error: () => {
          this.addingLesson = false;
          this.uploadingVideo = false;
          this.showToast('Lỗi khi tải tài liệu lên.');
        }
      });
      return;
    }

    this.executeCreateLesson(chapterId);
  }

  private executeCreateLesson(chapterId: string): void {
    if (this.newLesson.type === 'QUIZ') {
      if (this.quizDurationMinutes < 1 || this.quizDurationMinutes > 180) {
        this.showToast('Thời lượng quiz phải từ 1 đến 180 phút.');
        return;
      }
      if (!Number.isInteger(this.newLesson.quizQuestionCount)
        || !this.newLesson.quizQuestionCount || this.newLesson.quizQuestionCount < 1
        || this.newLesson.quizQuestionCount > 500) {
        this.showToast('Số câu hỏi phải từ 1 đến 500.');
        return;
      }
      this.newLesson.duration = this.quizDurationMinutes * 60;
    }
    const creatingQuiz = this.newLesson.type === 'QUIZ';
    const payload: CreateLessonRequest = {
      ...this.newLesson,
      allowSeeking: this.selectedCourse?.allowSeeking ?? this.newLesson.allowSeeking,
      isPreview: this.newLesson.type === 'VIDEO' && this.newLesson.isPreview
    };
    const videoFile = this.newLesson.type === 'VIDEO' ? this.selectedVideoFile : null;
    this.addingLesson = true;

    // Step 1: Create lesson in course-service
    this.courseService.createLesson(chapterId, payload).subscribe({
      next: created => {
        const targetChapter = this.chapters.find(ch => ch.id === chapterId);
        if (targetChapter) {
          if (!targetChapter.lessons) targetChapter.lessons = [];
          targetChapter.lessons.push(created);
        }

        // Step 2: If user chose a video file, upload to media-service with lessonId
        if (videoFile) {
          this.uploadVideoForLesson(created.id, videoFile, targetChapter);
        } else {
          this.addingLesson = false;
          this.activeChapterForLesson = null;
          this.resetLessonForm();
          if (creatingQuiz) {
            this.activeQuizLessonId = null;
            this.toggleQuizManager(created.id);
            setTimeout(() => {
              document.getElementById(`quiz-manager-${created.id}`)?.scrollIntoView({
                behavior: 'smooth',
                block: 'center'
              });
            });
            this.showToast('Đã tạo quiz. Bạn có thể cấu hình và thêm câu hỏi ngay bên dưới.');
          } else {
            this.showToast('Đã tạo bài học mới thành công.');
          }
        }
      },
      error: () => {
        this.addingLesson = false;
        this.showToast('Lỗi khi tạo bài học. Vui lòng kiểm tra lại thông tin.');
      }
    });
  }

  startPollingMediaStatus(lessonId: string, mediaId: string, chapterRef?: Chapter): void {
    if (this.processingLessonIds.has(lessonId)) {
      const existing = this.processingLessonIds.get(lessonId);
      if (existing?.timer) clearInterval(existing.timer);
    }

    const timer = setInterval(() => {
      this.mediaService.getMediaStatus(mediaId).subscribe({
        next: statusRes => {
          if (statusRes.status === 'READY') {
            clearInterval(timer);
            this.processingLessonIds.delete(lessonId);

            const ch = chapterRef || this.chapters.find(c => c.lessons?.some(l => l.id === lessonId));
            const l = ch?.lessons?.find(item => item.id === lessonId);
            if (l) {
              l.videoUrl = statusRes.hlsMasterPath || `lesson/hls/${mediaId}/master.m3u8`;
              l.videoStatus = 'READY';
              if (statusRes.durationSeconds && !l.duration) {
                l.duration = statusRes.durationSeconds;
              }
            }
            this.showToast('Video đã xử lý xong và sẵn sàng phát.');
          } else if (statusRes.status === 'FAILED') {
            clearInterval(timer);
            this.processingLessonIds.delete(lessonId);
            const ch = chapterRef || this.chapters.find(c => c.lessons?.some(l => l.id === lessonId));
            const l = ch?.lessons?.find(item => item.id === lessonId);
            if (l) {
              l.videoStatus = 'FAILED';
            }
            this.showToast('Xử lý video thất bại: ' + (statusRes.errorMessage || 'Lỗi transcode HLS.'));
          }
        },
        error: () => {
          // ignore transient poll error
        }
      });
    }, 3500);

    this.processingLessonIds.set(lessonId, { mediaId, timer });
  }

  // Upload video file to media-service, Kafka triggers worker HLS transcode (10s segments)
  private uploadVideoForLesson(lessonId: string, file: File, chapterRef?: Chapter): void {
    this.uploadingVideo = true;
    this.uploadingProgressText = 'Đang tải video lên...';

    this.mediaService.uploadVideo(file, lessonId).subscribe({
      next: mediaRes => {
        this.uploadingVideo = false;
        this.addingLesson = false;
        this.activeChapterForLesson = null;
        this.resetLessonForm();

        if (mediaRes.status === 'READY') {
          if (chapterRef && chapterRef.lessons) {
            const l = chapterRef.lessons.find(item => item.id === lessonId);
            if (l) {
              l.videoUrl = mediaRes.hlsMasterPath || `lesson/hls/${mediaRes.id}/master.m3u8`;
              l.videoStatus = 'READY';
            }
          }
          this.showToast('Video đã sẵn sàng.');
        } else {
          this.startPollingMediaStatus(lessonId, mediaRes.id, chapterRef);
          this.showToast('Video đã tải lên máy chủ, đang xử lý HLS...');
        }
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
    this.showToast('Đang tải video lên...');

    this.mediaService.uploadVideo(file, lessonId).subscribe({
      next: mediaRes => {
        this.uploadingLessonId = null;
        input.value = '';

        if (mediaRes.status === 'READY') {
          const l = chapter.lessons.find(item => item.id === lessonId);
          if (l) {
            l.videoUrl = mediaRes.hlsMasterPath || `lesson/hls/${mediaRes.id}/master.m3u8`;
            l.videoStatus = 'READY';
          }
          this.showToast('Video đã sẵn sàng.');
        } else {
          this.startPollingMediaStatus(lessonId, mediaRes.id, chapter);
          this.showToast('Video đã tải lên, đang xử lý HLS...');
        }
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
        if (this.activeQuizLessonId === lessonId) {
          this.activeQuizLessonId = null;
          this.quizQuestions = [];
        }
        this.showToast('Đã xóa bài học.');
      },
      error: () => {
        this.showToast('Không thể xóa bài học.');
      }
    });
  }

  private emptyQuizQuestion(): QuizQuestionRequest {
    return {
      questionText: '',
      difficulty: 'EASY',
      type: 'SINGLE',
      answerA: '',
      answerB: '',
      answerC: '',
      answerD: '',
      correctAnswers: ''
    };
  }

  toggleQuizManager(lessonId: string): void {
    if (this.activeQuizLessonId === lessonId) {
      this.activeQuizLessonId = null;
      return;
    }
    this.activeQuizLessonId = lessonId;
    this.resetQuizQuestionForm();
    this.showNewQuizQuestionForm = false;
    const lesson = this.chapters.flatMap(chapter => chapter.lessons || [])
      .find(item => item.id === lessonId);
    this.quizSettings = {
      questionCount: lesson?.quizQuestionCount || 10,
      durationMinutes: Math.max(1, Math.ceil((lesson?.duration || 600) / 60))
    };
    this.loadQuizQuestions(lessonId);
  }

  saveQuizSettings(lessonId: string): void {
    const { questionCount, durationMinutes } = this.quizSettings;
    if (!Number.isInteger(questionCount) || questionCount < 1 || questionCount > 500
      || !Number.isInteger(durationMinutes) || durationMinutes < 1 || durationMinutes > 180) {
      this.showToast('Số câu phải từ 1 đến 500 và thời lượng từ 1 đến 180 phút.');
      return;
    }
    if (this.quizQuestions.length > 0 && questionCount > this.quizQuestions.length) {
      this.showToast(`Ngân hàng mới có ${this.quizQuestions.length} câu, chưa đủ số câu đã chọn.`);
      return;
    }
    if (this.savingQuizSettings) return;
    this.savingQuizSettings = true;
    this.courseService.updateLesson(lessonId, {
      quizQuestionCount: questionCount,
      duration: durationMinutes * 60
    }).subscribe({
      next: updated => {
        const lesson = this.chapters.flatMap(chapter => chapter.lessons || [])
          .find(item => item.id === lessonId);
        if (lesson) {
          lesson.quizQuestionCount = updated.quizQuestionCount;
          lesson.duration = updated.duration;
        }
        this.savingQuizSettings = false;
        this.showToast('Đã lưu cấu hình bài kiểm tra.');
      },
      error: error => {
        this.savingQuizSettings = false;
        this.showToast(this.apiErrorMessage(error, 'Không thể lưu cấu hình bài kiểm tra.'));
      }
    });
  }

  private loadQuizQuestions(lessonId: string): void {
    this.loadingQuizQuestions = true;
    this.courseService.getQuizQuestions(lessonId).subscribe({
      next: questions => {
        this.quizQuestions = questions;
        this.loadingQuizQuestions = false;
      },
      error: error => {
        this.quizQuestions = [];
        this.loadingQuizQuestions = false;
        this.showToast(this.apiErrorMessage(error, 'Không thể tải câu hỏi quiz.'));
      }
    });
  }

  downloadQuizTemplate(lessonId: string): void {
    this.courseService.downloadQuizTemplate(lessonId).subscribe({
      next: file => {
        const url = URL.createObjectURL(file);
        const link = document.createElement('a');
        link.href = url;
        link.download = 'quiz-template.xlsx';
        link.click();
        URL.revokeObjectURL(url);
      },
      error: error => this.showToast(this.apiErrorMessage(error, 'Không thể tải mẫu Excel.'))
    });
  }

  importQuizFile(lessonId: string, event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;
    if (!file.name.toLowerCase().endsWith('.xlsx')) {
      this.showToast('Chỉ chấp nhận file Excel .xlsx.');
      input.value = '';
      return;
    }

    this.importingQuiz = true;
    this.courseService.importQuizQuestions(lessonId, file).subscribe({
      next: imported => {
        this.quizQuestions = [...this.quizQuestions, ...imported];
        this.showNewQuizQuestionForm = false;
        this.importingQuiz = false;
        input.value = '';
        this.showToast(`Đã nhập ${imported.length} câu hỏi.`);
      },
      error: error => {
        this.importingQuiz = false;
        input.value = '';
        this.showToast(this.apiErrorMessage(error, 'File Excel không đúng định dạng.'));
      }
    });
  }

  saveQuizQuestion(lessonId: string): void {
    const question = this.quizQuestionForm;
    const answers = question.correctAnswers.split(',').map(value => value.trim().toUpperCase()).filter(Boolean);
    if (
      !question.questionText.trim() ||
      !question.answerA.trim() || !question.answerB.trim() ||
      !question.answerC.trim() || !question.answerD.trim() ||
      !answers.length || (question.type === 'SINGLE' && answers.length !== 1) ||
      (question.type === 'MULTIPLE' && answers.length < 2) ||
      answers.some(answer => !['A', 'B', 'C', 'D'].includes(answer)) ||
      new Set(answers).size !== answers.length
    ) {
      this.showToast('Vui lòng nhập đủ nội dung, 4 lựa chọn và đáp án đúng hợp lệ.');
      return;
    }

    const request = { ...question, correctAnswers: answers.join(',') };
    const saveRequest = this.editingQuizQuestionId
      ? this.courseService.updateQuizQuestion(lessonId, this.editingQuizQuestionId, request)
      : this.courseService.createQuizQuestion(lessonId, request);
    saveRequest.subscribe({
      next: saved => {
        if (this.editingQuizQuestionId) {
          this.quizQuestions = this.quizQuestions.map(item => item.id === saved.id ? saved : item);
        } else {
          this.quizQuestions = [...this.quizQuestions, saved];
        }
        this.resetQuizQuestionForm();
        this.showNewQuizQuestionForm = false;
        this.showToast('Đã lưu câu hỏi quiz.');
      },
      error: error => this.showToast(this.apiErrorMessage(error, 'Không thể lưu câu hỏi quiz.'))
    });
  }

  editQuizQuestion(question: QuizQuestion): void {
    this.showNewQuizQuestionForm = false;
    this.editingQuizQuestionId = question.id;
    this.quizQuestionForm = {
      questionText: question.questionText,
      difficulty: question.difficulty,
      type: question.type,
      answerA: question.answerA,
      answerB: question.answerB,
      answerC: question.answerC,
      answerD: question.answerD,
      correctAnswers: question.correctAnswers || ''
    };
  }

  deleteQuizQuestion(lessonId: string, questionId: string): void {
    if (!confirm('Bạn có chắc chắn muốn xóa câu hỏi này?')) return;
    this.courseService.deleteQuizQuestion(lessonId, questionId).subscribe({
      next: () => {
        this.quizQuestions = this.quizQuestions.filter(question => question.id !== questionId);
        if (this.editingQuizQuestionId === questionId) this.resetQuizQuestionForm();
        this.showToast('Đã xóa câu hỏi.');
      },
      error: error => this.showToast(this.apiErrorMessage(error, 'Không thể xóa câu hỏi.'))
    });
  }

  deleteAllQuizQuestions(lessonId: string): void {
    if (!confirm('Xóa tất cả câu hỏi trong quiz này?')) return;
    this.courseService.deleteAllQuizQuestions(lessonId).subscribe({
      next: () => {
        this.quizQuestions = [];
        this.resetQuizQuestionForm();
        this.showNewQuizQuestionForm = false;
        this.showToast('Đã xóa tất cả câu hỏi trong quiz.');
      },
      error: error => this.showToast(this.apiErrorMessage(error, 'Không thể xóa câu hỏi.'))
    });
  }

  cancelQuizQuestionEdit(): void {
    this.resetQuizQuestionForm();
    this.showNewQuizQuestionForm = false;
  }

  addQuizQuestion(): void {
    this.resetQuizQuestionForm();
    this.showNewQuizQuestionForm = true;
  }

  private resetQuizQuestionForm(): void {
    this.quizQuestionForm = this.emptyQuizQuestion();
    this.editingQuizQuestionId = null;
  }

  private apiErrorMessage(error: { error?: { message?: string } }, fallback: string): string {
    return error.error?.message || fallback;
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
