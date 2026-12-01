import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { CourseService } from '../../../core/course.service';
import { AuthService } from '../../../core/auth.service';
import { PaymentService } from '../../../core/payment.service';
import { Course, CourseCurriculum, CourseLevel, CourseReview } from '../../../core/course.models';

@Component({
  selector: 'app-course-detail',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './course-detail.component.html',
  styleUrl: './course-detail.component.css'
})
export class CourseDetailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly courseService = inject(CourseService);
  private readonly paymentService = inject(PaymentService);
  readonly auth = inject(AuthService);

  courseId = '';
  course: Course | null = null;
  curriculum: CourseCurriculum | null = null;
  reviews: CourseReview[] = [];
  
  loading = true;
  error = '';
  enrolling = false;
  enrollSuccess = '';
  isEnrolled = false;

  get isCourseOwner(): boolean {
    return this.course?.teacherId === this.auth.getUserId();
  }

  get isTeacherViewingAnotherCourse(): boolean {
    return this.auth.getRole() === 'TEACHER' && !!this.course && !this.isCourseOwner;
  }

  get canPurchaseCourse(): boolean {
    const role = this.auth.getRole();
    return role === 'USER' || role === 'STUDENT';
  }

  // New review form
  newRating = 5;
  newComment = '';
  submittingReview = false;
  reviewError = '';

  // Accordion state: map chapterId -> boolean
  expandedChapters: { [key: string]: boolean } = {};

  ngOnInit(): void {
    this.route.paramMap.subscribe(params => {
      this.courseId = params.get('id') || '';
      if (this.courseId) {
        this.loadCourseData();
      }
    });
  }

  loadCourseData(): void {
    this.loading = true;
    this.error = '';

    // Fetch Course details
    const courseRequest$ = this.auth.getRole() === 'ADMIN'
      ? this.courseService.getAdminCourseById(this.courseId)
      : this.courseService.getCourseById(this.courseId);

    courseRequest$.subscribe({
      next: course => {
        this.course = course;
        this.loading = false;
        this.loadCurriculum();
        this.loadReviews();
        this.checkEnrollmentStatus();
      },
      error: () => {
        this.error = 'Không tìm thấy thông tin khóa học này hoặc khóa học chưa được công khai.';
        this.loading = false;
      }
    });
  }

  loadCurriculum(): void {
    this.courseService.getCurriculum(this.courseId).subscribe({
      next: curr => {
        this.curriculum = curr;
        // Expand first chapter by default
        if (curr.chapters && curr.chapters.length > 0) {
          this.expandedChapters[curr.chapters[0].id] = true;
        }
      },
      error: () => undefined
    });
  }

  loadReviews(): void {
    this.courseService.getReviews(this.courseId).subscribe({
      next: revs => {
        this.reviews = revs;
      },
      error: () => undefined
    });
  }

  checkEnrollmentStatus(): void {
    if (!this.auth.isAuthenticated() || !this.canEnroll()) return;
    this.courseService.getCourseProgress(this.courseId).subscribe({
      next: progress => {
        if (progress && progress.enrollmentId) {
          this.isEnrolled = true;
        }
      },
      error: () => {
        this.isEnrolled = false;
      }
    });
  }

  toggleChapter(chapterId: string): void {
    this.expandedChapters[chapterId] = !this.expandedChapters[chapterId];
  }

  canEnroll(): boolean {
    const role = this.auth.getRole();
    return !role || role === 'USER' || role === 'STUDENT';
  }

  isAdmin(): boolean {
    return this.auth.getRole() === 'ADMIN';
  }

  handleEnroll(): void {
    if (!this.auth.isAuthenticated()) {
      void this.router.navigate(['/login']);
      return;
    }

    if (!this.course) return;

    if (this.isCourseOwner) {
      void this.router.navigate(['/learn', this.courseId]);
      return;
    }

    if (!this.canPurchaseCourse) return;

    if (this.isEnrolled) {
      void this.router.navigate(['/learn', this.courseId]);
      return;
    }

    this.enrolling = true;
    this.enrollSuccess = '';

    if (this.course.isFree) {
      // Free enrollment
      this.courseService.enrollCourse(this.courseId).subscribe({
        next: () => {
          this.enrolling = false;
          this.isEnrolled = true;
          void this.router.navigate(['/learn', this.courseId]);
        },
        error: () => {
          this.enrolling = false;
          this.error = 'Đăng ký khóa học không thành công. Vui lòng thử lại sau.';
        }
      });
    } else {
      // Paid course -> create VNPay order
      this.paymentService.createOrder(this.courseId).subscribe({
        next: order => {
          this.enrolling = false;
          if (order.paymentUrl) {
            window.location.href = order.paymentUrl;
          } else {
            this.error = 'Không nhận được đường dẫn thanh toán. Vui lòng thử lại.';
          }
        },
        error: () => {
          this.enrolling = false;
          this.error = 'Không thể khởi tạo đơn hàng thanh toán. Vui lòng thử lại.';
        }
      });
    }
  }

  submitReview(): void {
    if (!this.newComment.trim() || this.submittingReview) return;
    this.submittingReview = true;
    this.reviewError = '';

    this.courseService.createReview(this.courseId, this.newRating, this.newComment.trim()).subscribe({
      next: rev => {
        this.reviews.unshift(rev);
        this.newComment = '';
        this.submittingReview = false;
      },
      error: () => {
        this.reviewError = 'Không thể gửi đánh giá. Bạn cần tham gia khóa học trước khi đánh giá.';
        this.submittingReview = false;
      }
    });
  }

  formatPrice(price: number): string {
    if (!price || price === 0) return 'Miễn phí';
    return new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(price);
  }

  formatDuration(seconds?: number): string {
    if (!seconds) return '5 phút';
    const mins = Math.ceil(seconds / 60);
    return `${mins} phút`;
  }

  levelLabel(level: CourseLevel): string {
    switch (level) {
      case 'BEGINNER': return 'Cơ bản';
      case 'INTERMEDIATE': return 'Trung cấp';
      case 'ADVANCED': return 'Nâng cao';
      default: return level;
    }
  }

  totalLessons(): number {
    if (!this.curriculum?.chapters) return 0;
    return this.curriculum.chapters.reduce((sum, ch) => sum + (ch.lessons?.length || 0), 0);
  }
}
