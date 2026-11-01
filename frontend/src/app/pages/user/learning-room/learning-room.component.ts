import { Component, ElementRef, OnDestroy, OnInit, ViewChild, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { CourseService } from '../../../core/course.service';
import { environment } from '../../../../environments/environment';
import {
  ChapterProgress,
  CourseProgress,
  LearningProgress,
  Lesson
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

  courseId = '';
  activeLessonId = '';

  progress: CourseProgress | null = null;
  activeLesson: LearningProgress | Lesson | null = null;
  activeChapterTitle = '';

  loading = true;
  error = '';
  completingLesson = false;
  toastMessage = '';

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
        this.activeLesson = found.lesson;
        this.activeChapterTitle = found.chapterTitle;
        this.resetVideoPlayer();
        return;
      }
    }

    // Default: find first incompleted lesson, or the first lesson
    const firstIncomplete = allLessons.find(item => item.lesson.completionStatus !== 'COMPLETED');
    const target = firstIncomplete || allLessons[0];
    this.activeLesson = target.lesson;
    this.activeLessonId = target.lesson.lessonId;
    this.activeChapterTitle = target.chapterTitle;
    this.resetVideoPlayer();
  }

  switchLesson(chTitle: string, lesson: LearningProgress): void {
    this.activeChapterTitle = chTitle;
    this.activeLesson = lesson;
    this.activeLessonId = lesson.lessonId;
    this.resetVideoPlayer();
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

  // Handle anti-seeking logic if allowSeeking is false
  onTimeUpdate(event: Event): void {
    const video = event.target as HTMLVideoElement;
    if (!video) return;

    const canSeek = this.activeLesson?.allowSeeking ?? this.progress?.allowSeeking ?? true;
    if (!canSeek) {
      // If user skipped ahead of max time watched + 2s threshold
      if (video.currentTime > this.maxTimeWatched + 2) {
        video.currentTime = this.maxTimeWatched;
        this.showToast('Khóa học này yêu cầu xem tuần tự, không hỗ trợ tua vượt thời lượng đã học.');
      } else if (video.currentTime > this.maxTimeWatched) {
        this.maxTimeWatched = video.currentTime;
      }
    }
  }

  onVideoEnded(): void {
    if (this.activeLesson && (this.activeLesson as LearningProgress).completionStatus !== 'COMPLETED') {
      this.markComplete();
    }
  }

  markComplete(): void {
    if (!this.activeLessonId || this.completingLesson) return;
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
}
