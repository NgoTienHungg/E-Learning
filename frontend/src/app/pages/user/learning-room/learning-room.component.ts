import { Component, ElementRef, HostListener, OnDestroy, OnInit, ViewChild, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { ActivatedRoute, CanDeactivateFn, Router, RouterLink } from '@angular/router';
import { CourseService } from '../../../core/course.service';
import { environment } from '../../../../environments/environment';
import {
  ChapterProgress,
  CourseProgress,
  LearningProgress,
  Lesson,
  QuizAttempt,
  QuizAttemptHistory,
  QuizQuestion,
  QuizSubmissionResult
} from '../../../core/course.models';

@Component({
  selector: 'app-learning-room',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './learning-room.component.html',
  styleUrl: './learning-room.component.css'
})
export class LearningRoomComponent implements OnInit, OnDestroy {
  @ViewChild('videoPlayer') videoPlayerRef!: ElementRef<HTMLVideoElement>;

  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly courseService = inject(CourseService);
  private readonly sanitizer = inject(DomSanitizer);

  courseId = '';
  activeLessonId = '';

  progress: CourseProgress | null = null;
  activeLesson: LearningProgress | Lesson | null = null;
  activeChapterTitle = '';

  loading = true;
  error = '';
  completingLesson = false;
  toastMessage = '';
  quizQuestions: QuizQuestion[] = [];
  quizLoading = false;
  quizSubmitting = false;
  studentAnswers: Record<string, string[]> = {};
  quizResult: QuizSubmissionResult | null = null;
  quizAttemptId = '';
  quizExpiresAt = '';
  quizSecondsLeft = 0;
  quizHistory: QuizAttemptHistory[] = [];
  quizQuestionListOpen = false;
  quizStartConfirmationOpen = false;
  private pendingQuizLesson: { chapterTitle: string; lesson: LearningProgress } | null = null;
  private quizTimer: ReturnType<typeof setInterval> | null = null;

  // Max watched time for anti-seeking enforcement
  private maxTimeWatched = 0;
  private hlsInstance: any = null;

  ngOnInit(): void {
    this.route.paramMap.subscribe(params => {
      this.courseId = params.get('courseId') || '';
      const lessonParam = params.get('lessonId');
      if (lessonParam) {
        this.activeLessonId = lessonParam;
      }
      if (this.courseId) {
        this.loadProgressAndLesson();
      }
    });
  }

  ngOnDestroy(): void {
    this.clearQuizTimer();
    if (this.hlsInstance) {
      this.hlsInstance.destroy();
      this.hlsInstance = null;
    }
  }

  loadProgressAndLesson(): void {
    this.loading = true;
    this.error = '';

    this.courseService.getCourseProgress(this.courseId).subscribe({
      next: prog => {
        this.progress = prog;
        this.loading = false;

        // Find current lesson or pick first available/incompleted
        this.selectInitialLesson();
      },
      error: () => {
        this.error = 'Không thể tải tiến độ học tập hoặc bạn chưa ghi danh khóa học này.';
        this.loading = false;
      }
    });
  }

  private selectInitialLesson(): void {
    if (!this.progress?.chapters || this.progress.chapters.length === 0) return;

    // Flatten all lessons
    const allLessons: { chapterTitle: string; lesson: LearningProgress }[] = [];
    for (const ch of this.progress.chapters) {
      if (ch.lessons) {
        for (const l of ch.lessons) {
          allLessons.push({ chapterTitle: ch.chapterTitle, lesson: l });
        }
      }
    }

    if (allLessons.length === 0) return;

    if (this.activeLessonId) {
      const found = allLessons.find(item => item.lesson.lessonId === this.activeLessonId);
      if (found) {
        this.activateLesson(found.chapterTitle, found.lesson);
        return;
      }
    }

    // Default: find first incompleted lesson, or the first lesson
    const firstIncomplete = allLessons.find(item => item.lesson.completionStatus !== 'COMPLETED');
    const target = firstIncomplete || allLessons[0];
    this.activateLesson(target.chapterTitle, target.lesson);
    this.activeLessonId = target.lesson.lessonId;
  }

  switchLesson(chTitle: string, lesson: LearningProgress): void {
    if (lesson.type === 'QUIZ' && this.progress?.enrollmentId) {
      this.pendingQuizLesson = { chapterTitle: chTitle, lesson };
      this.quizStartConfirmationOpen = true;
      return;
    }
    if (!this.canDeactivate()) return;
    this.activateLesson(chTitle, lesson);
  }

  resolveQuizStartConfirmation(confirmed: boolean): void {
    const pendingQuizLesson = this.pendingQuizLesson;
    this.pendingQuizLesson = null;
    this.quizStartConfirmationOpen = false;

    if (!confirmed || !pendingQuizLesson || !this.canDeactivate()) return;
    this.activateLesson(pendingQuizLesson.chapterTitle, pendingQuizLesson.lesson);
  }

  canDeactivate(): boolean {
    if (this.quizSubmitting) {
      this.showToast('Vui lòng đợi hệ thống nộp bài kiểm tra.');
      return false;
    }
    if (!this.hasUnfinishedQuiz()) return true;
    return confirm('Bạn có chắc muốn hủy bài kiểm tra và rời khỏi trang không? Các câu trả lời chưa nộp sẽ bị mất.');
  }

  @HostListener('window:beforeunload', ['$event'])
  confirmBeforeUnload(event: BeforeUnloadEvent): void {
    if (!this.hasUnfinishedQuiz()) return;
    event.preventDefault();
    event.returnValue = '';
  }

  private activateLesson(chTitle: string, lesson: LearningProgress): void {
    this.clearQuizTimer();
    this.activeChapterTitle = chTitle;
    this.activeLesson = lesson;
    this.activeLessonId = lesson.lessonId;
    this.quizQuestions = [];
    this.quizLoading = false;
    this.quizSubmitting = false;
    this.studentAnswers = {};
    this.quizResult = null;
    this.quizAttemptId = '';
    this.quizExpiresAt = '';
    this.quizSecondsLeft = 0;
    this.quizHistory = [];
    this.quizQuestionListOpen = false;
    this.resetVideoPlayer();
    if (lesson.type === 'QUIZ' && this.progress?.enrollmentId) {
      this.loadStudentQuiz(lesson.lessonId);
    }
  }

  private loadStudentQuiz(lessonId: string): void {
    this.quizLoading = true;
    this.courseService.startStudentQuiz(lessonId).subscribe({
      next: (attempt: QuizAttempt) => {
        if (this.activeLessonId !== lessonId) return;
        this.quizQuestions = attempt.questions;
        this.quizAttemptId = attempt.attemptId;
        this.quizExpiresAt = attempt.expiresAt;
        this.updateQuizCountdown();
        this.quizLoading = false;
        this.startQuizTimer();
      },
      error: error => {
        if (this.activeLessonId !== lessonId) return;
        this.quizLoading = false;
        this.showToast(error.error?.message || 'Không thể bắt đầu quiz. Vui lòng thử lại.');
      }
    });
    this.loadQuizHistory(lessonId);
  }

  private loadQuizHistory(lessonId: string): void {
    this.courseService.getStudentQuizHistory(lessonId).subscribe({
      next: history => {
        if (this.activeLessonId === lessonId) this.quizHistory = history;
      },
      error: () => {
        if (this.activeLessonId === lessonId) this.showToast('Không thể tải lịch sử làm bài quiz.');
      }
    });
  }

  private startQuizTimer(): void {
    this.clearQuizTimer();
    this.quizTimer = setInterval(() => {
      this.updateQuizCountdown();
      if (this.quizSecondsLeft === 0) {
        this.clearQuizTimer();
        this.submitQuiz(true);
      }
    }, 1000);
  }

  private updateQuizCountdown(): void {
    this.quizSecondsLeft = Math.max(0, Math.ceil(
      (new Date(this.quizExpiresAt).getTime() - Date.now()) / 1000
    ));
  }

  private clearQuizTimer(): void {
    if (this.quizTimer) {
      clearInterval(this.quizTimer);
      this.quizTimer = null;
    }
  }

  private hasUnfinishedQuiz(): boolean {
    if (this.activeLesson?.type !== 'QUIZ' || this.quizResult || this.quizSubmitting) return false;
    if (this.quizLoading) return true;
    return !!this.quizAttemptId && !!this.quizExpiresAt
      && new Date(this.quizExpiresAt).getTime() > Date.now();
  }

  quizOptions(question: QuizQuestion): { key: string; text: string }[] {
    return [
      { key: 'A', text: question.answerA },
      { key: 'B', text: question.answerB },
      { key: 'C', text: question.answerC },
      { key: 'D', text: question.answerD }
    ];
  }

  isQuizAnswerSelected(questionId: string, answer: string): boolean {
    return this.studentAnswers[questionId]?.includes(answer) ?? false;
  }

  isQuizQuestionAnswered(questionId: string): boolean {
    return (this.studentAnswers[questionId]?.length || 0) > 0;
  }

  updateQuizAnswer(question: QuizQuestion, answer: string, event: Event): void {
    const checked = (event.target as HTMLInputElement).checked;
    const current = this.studentAnswers[question.id] || [];
    this.studentAnswers[question.id] = question.type === 'SINGLE'
      ? (checked ? [answer] : [])
      : (checked ? [...current, answer] : current.filter(value => value !== answer));
    this.quizResult = null;
  }

  get canSubmitQuiz(): boolean {
    return this.quizQuestions.length > 0
      && !!this.quizAttemptId
      && !this.quizResult
      && !this.quizSubmitting;
  }

  get answeredQuizCount(): number {
    return this.quizQuestions.filter(question => (this.studentAnswers[question.id]?.length || 0) > 0).length;
  }

  get unansweredQuizCount(): number {
    return this.quizQuestions.length - this.answeredQuizCount;
  }

  submitQuiz(isTimeout = false): void {
    if (!this.activeLessonId || !this.canSubmitQuiz) return;
    if (!isTimeout && this.quizSecondsLeft > 0) {
      const message = this.unansweredQuizCount > 0
        ? `Bạn còn ${this.unansweredQuizCount} câu chưa trả lời. Bạn có chắc muốn nộp bài sớm không?`
        : 'Bạn vẫn còn thời gian làm bài. Bạn có chắc muốn nộp bài sớm không?';
      if (!confirm(message)) return;
    }
    this.quizSubmitting = true;
    this.clearQuizTimer();
    const submittedLessonId = this.activeLessonId;
    const submittedAttemptId = this.quizAttemptId;
    const answers = this.quizQuestions
      .filter(question => (this.studentAnswers[question.id]?.length || 0) > 0)
      .map(question => ({
      questionId: question.id,
      selectedAnswers: this.studentAnswers[question.id]
    }));
    this.courseService.submitQuiz(submittedLessonId, submittedAttemptId, answers).subscribe({
      next: result => {
        if (this.activeLessonId !== submittedLessonId || this.quizAttemptId !== submittedAttemptId) return;
        this.quizResult = result;
        this.quizSubmitting = false;
        this.quizAttemptId = '';
        this.loadQuizHistory(submittedLessonId);
        this.courseService.getCourseProgress(this.courseId).subscribe({
          next: progress => {
            this.progress = progress;
            const current = progress.chapters
              .flatMap(chapter => chapter.lessons)
              .find(lesson => lesson.lessonId === this.activeLessonId);
            if (current) this.activeLesson = current;
          },
          error: () => this.showToast('Đã nộp quiz nhưng không thể tải lại tiến độ.')
        });
      },
      error: error => {
        if (this.activeLessonId !== submittedLessonId || this.quizAttemptId !== submittedAttemptId) return;
        this.quizSubmitting = false;
        if (!isTimeout && this.quizSecondsLeft > 0) this.startQuizTimer();
        this.showToast(error.error?.message || 'Không thể nộp quiz. Vui lòng kiểm tra câu trả lời.');
      }
    });
  }

  restartQuiz(): void {
    if (!this.activeLessonId || this.quizLoading) return;
    this.quizQuestions = [];
    this.studentAnswers = {};
    this.quizResult = null;
    this.quizAttemptId = '';
    this.loadStudentQuiz(this.activeLessonId);
  }

  goToQuizQuestion(index: number): void {
    this.quizQuestionListOpen = false;
    document.getElementById(`quiz-question-${index}`)?.scrollIntoView({
      behavior: 'smooth',
      block: 'center'
    });
  }

  toggleQuizQuestionList(): void {
    this.quizQuestionListOpen = !this.quizQuestionListOpen;
  }

  returnToLessonList(): void {
    this.quizQuestionListOpen = false;
    this.router.navigate(['/courses', this.courseId]);
  }

  formatQuizTime(seconds: number): string {
    const hours = Math.floor(seconds / 3600);
    const minutes = Math.floor((seconds % 3600) / 60);
    const remainingSeconds = seconds % 60;
    return [hours, minutes, remainingSeconds].map(value => value.toString().padStart(2, '0')).join(':');
  }

  formatAttemptDuration(seconds: number): string {
    const minutes = Math.floor(seconds / 60);
    const remainingSeconds = seconds % 60;
    return `${minutes} phút ${remainingSeconds} giây`;
  }

  get videoStreamUrl(): string {
    const raw = this.activeLesson?.videoUrl;
    if (!raw) return '';
    if (raw.startsWith('http://') || raw.startsWith('https://') || raw.startsWith('blob:')) {
      return raw;
    }
    const clean = raw.startsWith('/') ? raw : '/' + raw;
    if (!clean.startsWith('/media/')) {
      return `${environment.apiGatewayUrl}/media/${raw}`;
    }
    return `${environment.apiGatewayUrl}${clean}`;
  }

  private resetVideoPlayer(): void {
    this.maxTimeWatched = 0;
    setTimeout(() => {
      const url = this.videoStreamUrl;
      const video = this.videoPlayerRef?.nativeElement;
      if (!video) return;

      if (this.hlsInstance) {
        this.hlsInstance.destroy();
        this.hlsInstance = null;
      }

      if (url && url.includes('.m3u8')) {
        const win = window as any;
        if (win.Hls && win.Hls.isSupported()) {
          this.hlsInstance = new win.Hls();
          this.hlsInstance.loadSource(url);
          this.hlsInstance.attachMedia(video);
        } else if (video.canPlayType('application/vnd.apple.mpegurl')) {
          video.src = url;
        } else {
          // Dynamic load Hls.js script
          const script = document.createElement('script');
          script.src = 'https://cdn.jsdelivr.net/npm/hls.js@1';
          script.onload = () => {
            if (win.Hls?.isSupported()) {
              this.hlsInstance = new win.Hls();
              this.hlsInstance.loadSource(url);
              this.hlsInstance.attachMedia(video);
            }
          };
          document.head.appendChild(script);
        }
      } else if (url) {
        video.src = url;
      }

      video.currentTime = 0;
      video.load();
    }, 50);
  }

  get canSeek(): boolean {
    const courseAllows = this.progress?.allowSeeking ?? true;
    const lessonAllows = this.activeLesson?.allowSeeking ?? true;
    return courseAllows && lessonAllows;
  }

  get safeDocumentUrl(): SafeResourceUrl | null {
    const raw = this.activeLesson?.documentUrl;
    if (!raw) return null;
    return this.sanitizer.bypassSecurityTrustResourceUrl(raw);
  }

  // Handle anti-seeking logic if allowSeeking is false
  onTimeUpdate(event: Event): void {
    const video = event.target as HTMLVideoElement;
    if (!video) return;

    if (!this.canSeek) {
      // If user skipped ahead of max time watched + 1s threshold
      if (video.currentTime > this.maxTimeWatched + 1) {
        video.currentTime = this.maxTimeWatched;
        this.showToast('Khóa học này yêu cầu xem tuần tự, không hỗ trợ tua vượt thời lượng đã học.');
      } else if (video.currentTime > this.maxTimeWatched) {
        this.maxTimeWatched = video.currentTime;
      }
    }
  }

  onVideoSeeking(event: Event): void {
    const video = event.target as HTMLVideoElement;
    if (!video) return;

    if (!this.canSeek && video.currentTime > this.maxTimeWatched + 0.5) {
      video.currentTime = this.maxTimeWatched;
      this.showToast('Khóa học này yêu cầu xem tuần tự, không hỗ trợ tua vượt thời lượng đã học.');
    }
  }

  @HostListener('window:keydown', ['$event'])
  handleKeyboardSeeking(event: KeyboardEvent): void {
    if (this.canSeek) return;
    const target = event.target as HTMLElement;
    if (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA') return;
    if (['ArrowRight', 'PageUp', 'l', 'L'].includes(event.key)) {
      const video = this.videoPlayerRef?.nativeElement;
      if (video && !video.paused) {
        event.preventDefault();
        this.showToast('Khóa học này không cho phép tua vượt thời lượng đã học.');
      }
    }
  }

  onVideoEnded(): void {
    if (this.progress?.enrollmentId
      && this.activeLesson
      && (this.activeLesson as LearningProgress).completionStatus !== 'COMPLETED') {
      this.markComplete();
    }
  }

  markComplete(): void {
    if (!this.progress?.enrollmentId || !this.activeLessonId
      || this.completingLesson || this.activeLesson?.type === 'QUIZ') return;
    this.completingLesson = true;

    this.courseService.completeLesson(this.activeLessonId).subscribe({
      next: updatedProgress => {
        this.progress = updatedProgress;
        this.completingLesson = false;
        this.showToast('Chúc mừng! Bạn đã hoàn thành bài học.');

        // Update active lesson completion status locally
        if (this.activeLesson && 'completionStatus' in this.activeLesson) {
          (this.activeLesson as LearningProgress).completionStatus = 'COMPLETED';
        }

        // Auto transition to next lesson if available
        this.navigateToNextLesson();
      },
      error: () => {
        this.completingLesson = false;
        this.showToast('Lỗi cập nhật tiến độ bài học. Vui lòng thử lại.');
      }
    });
  }

  private navigateToNextLesson(): void {
    if (!this.progress?.chapters) return;
    let foundCurrent = false;

    for (const ch of this.progress.chapters) {
      for (const l of ch.lessons || []) {
        if (foundCurrent) {
          // Switch to this next lesson
          this.switchLesson(ch.chapterTitle, l);
          return;
        }
        if (l.lessonId === this.activeLessonId) {
          foundCurrent = true;
        }
      }
    }
  }

  showToast(msg: string): void {
    this.toastMessage = msg;
    setTimeout(() => {
      this.toastMessage = '';
    }, 3500);
  }

  isLessonCompleted(lesson: LearningProgress): boolean {
    return lesson.completionStatus === 'COMPLETED';
  }

  get currentLessonTitle(): string {
    if (!this.activeLesson) return 'Bài học';
    if ('title' in this.activeLesson && this.activeLesson.title) return this.activeLesson.title;
    if ('lessonTitle' in this.activeLesson && (this.activeLesson as LearningProgress).lessonTitle) {
      return (this.activeLesson as LearningProgress).lessonTitle;
    }
    return 'Bài học';
  }

  get isCurrentLessonCompleted(): boolean {
    if (!this.activeLesson) return false;
    if ('completionStatus' in this.activeLesson) {
      return (this.activeLesson as LearningProgress).completionStatus === 'COMPLETED';
    }
    return false;
  }

  get isOwnerPreview(): boolean {
    return !!this.progress && !this.progress.enrollmentId;
  }
}

export const canDeactivateLearningRoom: CanDeactivateFn<LearningRoomComponent> =
  component => component.canDeactivate();
